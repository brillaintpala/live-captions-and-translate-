package com.voxlive.captions.engine.ai

import android.content.Context
import com.voxlive.captions.engine.speech.VoskModelManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

enum class VoicePackKind { SUPERTONIC, KOKORO, KITTEN, PIPER }

data class VoicePackSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val languages: String,
    val voicesCount: Int,
    val sizeMb: Int,
    val kind: VoicePackKind,
    val license: String,
    val url: String,
    val recommended: Boolean = false
)

data class VoiceDownloadState(
    val id: String,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedMbps: Float = 0f,
    val isDownloading: Boolean = false,
    val isExtracting: Boolean = false,
    val error: String? = null
)

/**
 * Manages downloadable offline Neural AI TTS voice packs (sherpa-onnx v1.13.8 compatible ZIPs)
 * with app-scoped background downloads (closing sheets/switching tabs never cancels downloads!),
 * live progress bars, speed readout, strict per-kind validation, Zip Slip protection & Retry.
 */
class VoicePackManager(context: Context) {

    private val rootDir = File(context.noBackupFilesDir, "ai_voices").apply { mkdirs() }
    private val activeConns = ConcurrentHashMap<String, HttpURLConnection>()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _installedIds = MutableStateFlow<Set<String>>(emptySet())
    val installedIds: StateFlow<Set<String>> = _installedIds.asStateFlow()

    private val _downloads = MutableStateFlow<Map<String, VoiceDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, VoiceDownloadState>> = _downloads.asStateFlow()

    init {
        refreshInstalled()
    }

    fun refreshInstalled() {
        val ids = catalog
            .filter { spec -> isValidVoiceDir(File(rootDir, spec.id), spec.kind) }
            .map { it.id }
            .toSet()
        _installedIds.value = ids
    }

    fun getInstalledDir(id: String): File? {
        val spec = findById(id) ?: return null
        val dir = File(rootDir, id)
        return if (isValidVoiceDir(dir, spec.kind)) dir else null
    }

    fun getFirstInstalled(): Pair<VoicePackSpec, File>? {
        val ids = _installedIds.value
        val spec = catalog.firstOrNull { it.id in ids } ?: return null
        val dir = getInstalledDir(spec.id) ?: return null
        return spec to dir
    }

    fun totalInstalledMb(): Int {
        val ids = _installedIds.value
        return catalog.filter { it.id in ids }.sumOf { it.sizeMb }
    }

    /**
     * Launches download in an app-wide coroutine scope so closing the bottom sheet or switching
     * tabs never interrupts the download.
     */
    fun startDownload(spec: VoicePackSpec, onDone: (Result<File>) -> Unit = {}) {
        if (jobs[spec.id]?.isActive == true) return
        val job = scope.launch {
            val res = downloadAndInstall(spec)
            withContext(Dispatchers.Main) { onDone(res) }
        }
        jobs[spec.id] = job
    }

    fun cancel(id: String) {
        jobs.remove(id)?.cancel()
        activeConns.remove(id)?.disconnect()
        _downloads.update { it - id }
    }

    fun delete(id: String): Boolean {
        cancel(id)
        val ok = File(rootDir, id).let { if (it.exists()) it.deleteRecursively() else true }
        refreshInstalled()
        return ok
    }

    suspend fun downloadAndInstall(spec: VoicePackSpec): Result<File> = withContext(Dispatchers.IO) {
        val zipFile = File(rootDir, "${spec.id}.zip.part")
        val stageDir = File(rootDir, "${spec.id}.extracting")
        val targetDir = File(rootDir, spec.id)

        _downloads.update {
            it + (spec.id to VoiceDownloadState(
                id = spec.id,
                totalBytes = spec.sizeMb * 1_000_000L,
                isDownloading = true
            ))
        }

        try {
            var currentUrl = spec.url
            var conn: HttpURLConnection
            var redirects = 0
            while (true) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 45_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "VoxLive/1.6")
                }
                activeConns[spec.id] = conn
                val code = conn.responseCode
                if (code in 301..308 && redirects < 6) {
                    val loc = conn.getHeaderField("Location") ?: break
                    conn.disconnect()
                    currentUrl = loc
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Server returned HTTP $code")
                }
                break
            }

            val total = conn.contentLengthLong.takeIf { it > 0L } ?: (spec.sizeMb * 1_000_000L)
            val startMs = System.currentTimeMillis()
            var downloaded = 0L
            var lastEmitMs = 0L
            val buf = ByteArray(32 * 1024)

            BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                FileOutputStream(zipFile).use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs > 120L || downloaded >= total) {
                            lastEmitMs = now
                            val elapsedSec = ((now - startMs).coerceAtLeast(1L)) / 1000f
                            val mbps = (downloaded / 1_048_576f) / elapsedSec
                            _downloads.update {
                                it + (spec.id to VoiceDownloadState(
                                    id = spec.id,
                                    progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f),
                                    bytesDownloaded = downloaded,
                                    totalBytes = total,
                                    speedMbps = mbps,
                                    isDownloading = true
                                ))
                            }
                        }
                    }
                }
            }
            activeConns.remove(spec.id)?.disconnect()

            _downloads.update {
                it + (spec.id to VoiceDownloadState(
                    id = spec.id,
                    progress = 1f,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    isExtracting = true
                ))
            }

            if (stageDir.exists()) stageDir.deleteRecursively()
            stageDir.mkdirs()
            safeUnzip(zipFile, stageDir)
            zipFile.delete()

            val payloadDir = findPayloadDir(stageDir, spec.kind)
                ?: throw IllegalStateException("Extracted ZIP is missing required model files for ${spec.name}")

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!payloadDir.renameTo(targetDir)) {
                payloadDir.copyRecursively(targetDir, overwrite = true)
            }
            if (stageDir.exists()) stageDir.deleteRecursively()

            if (!isValidVoiceDir(targetDir, spec.kind)) {
                targetDir.deleteRecursively()
                throw IllegalStateException("Pack verification failed after extraction")
            }

            refreshInstalled()
            _downloads.update { it - spec.id }
            Result.success(targetDir)
        } catch (e: CancellationException) {
            if (zipFile.exists()) zipFile.delete()
            if (stageDir.exists()) stageDir.deleteRecursively()
            _downloads.update { it - spec.id }
            throw e
        } catch (e: Exception) {
            if (zipFile.exists()) zipFile.delete()
            if (stageDir.exists()) stageDir.deleteRecursively()
            _downloads.update {
                it + (spec.id to VoiceDownloadState(
                    id = spec.id,
                    error = e.message ?: "Download failed"
                ))
            }
            Result.failure(e)
        } finally {
            activeConns.remove(spec.id)?.disconnect()
            jobs.remove(spec.id)
        }
    }

    private fun findPayloadDir(stageDir: File, kind: VoicePackKind): File? {
        if (isValidVoiceDir(stageDir, kind)) return stageDir
        val subDirs = stageDir.walkTopDown().maxDepth(2).filter { it.isDirectory && it != stageDir }
        return subDirs.firstOrNull { isValidVoiceDir(it, kind) }
    }

    private fun safeUnzip(zipFile: File, destDir: File) {
        val buf = ByteArray(32 * 1024)
        ZipInputStream(BufferedInputStream(zipFile.inputStream(), 64 * 1024)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = VoskModelManager.resolveSafeZipEntry(destDir, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { fos ->
                        while (true) {
                            val r = zis.read(buf)
                            if (r <= 0) break
                            fos.write(buf, 0, r)
                        }
                    }
                }
                zis.closeEntry()
            }
        }
    }

    private fun isValidVoiceDir(dir: File, kind: VoicePackKind): Boolean {
        if (!dir.isDirectory) return false
        val files = dir.walkTopDown().maxDepth(3).filter { it.isFile }.toList()
        val names = files.map { it.name.lowercase() }.toSet()
        val hasOnnx = files.any { it.name.endsWith(".onnx", ignoreCase = true) && it.length() > 10_000L }
        if (!hasOnnx) return false
        val hasEspeak = dir.walkTopDown().maxDepth(3).any { it.isDirectory && it.name == "espeak-ng-data" }
        val hasLexicon = names.any { it.startsWith("lexicon") && it.endsWith(".txt") }
        return when (kind) {
            VoicePackKind.SUPERTONIC ->
                "tts.json" in names && "unicode_indexer.bin" in names && "voice.bin" in names &&
                    files.count { it.name.endsWith(".onnx", ignoreCase = true) } >= 4
            VoicePackKind.KOKORO ->
                "voices.bin" in names && "tokens.txt" in names && (hasEspeak || hasLexicon)
            VoicePackKind.KITTEN ->
                "voices.bin" in names && "tokens.txt" in names && hasEspeak
            VoicePackKind.PIPER ->
                "tokens.txt" in names && (hasEspeak || hasLexicon)
        }
    }

    companion object {
        private const val BASE = "https://github.com/eserero/Sherpa-Voices/releases/download/voices-1"

        val catalog: List<VoicePackSpec> = listOf(
            VoicePackSpec(
                id = "supertonic-3-int8",
                name = "Supertonic-3 Multilingual AI",
                subtitle = "Best all-round · 31 languages · zero espeak dependency",
                languages = "EN, HI, ES, FR, DE, JA, KO, PT, IT, AR, VI, ZH +19",
                voicesCount = 10,
                sizeMb = 145,
                kind = VoicePackKind.SUPERTONIC,
                license = "MIT / OpenRAIL-M",
                url = "$BASE/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.zip",
                recommended = true
            ),
            VoicePackSpec(
                id = "kokoro-multi-lang-v1_0",
                name = "Kokoro Multilingual Studio (82M)",
                subtitle = "Ultra-natural studio narration · 53 expressive speakers",
                languages = "EN, ZH",
                voicesCount = 53,
                sizeMb = 371,
                kind = VoicePackKind.KOKORO,
                license = "Apache-2.0",
                url = "$BASE/kokoro-multi-lang-v1_0.zip"
            ),
            VoicePackSpec(
                id = "kokoro-en-v0_19",
                name = "Kokoro English Studio (82M)",
                subtitle = "Crisp natural English lectures · 11 voices",
                languages = "EN",
                voicesCount = 11,
                sizeMb = 360,
                kind = VoicePackKind.KOKORO,
                license = "Apache-2.0",
                url = "$BASE/kokoro-en-v0_19.zip"
            ),
            VoicePackSpec(
                id = "kitten-nano-en-v0_2-fp16",
                name = "Kitten Nano English (Fast)",
                subtitle = "Tiny 33 MB neural pack · super fast generation",
                languages = "EN",
                voicesCount = 8,
                sizeMb = 33,
                kind = VoicePackKind.KITTEN,
                license = "Apache-2.0",
                url = "$BASE/kitten-nano-en-v0_2-fp16.zip"
            ),
            VoicePackSpec(
                id = "vits-piper-en_GB-cori-high",
                name = "Piper Cori (UK High-Fi)",
                subtitle = "Natural British female voice · high fidelity",
                languages = "en-GB",
                voicesCount = 1,
                sizeMb = 115,
                kind = VoicePackKind.PIPER,
                license = "Public Domain",
                url = "$BASE/vits-piper-en_GB-cori-high.zip"
            ),
            VoicePackSpec(
                id = "vits-piper-en_US-ryan-high",
                name = "Piper Ryan (US Male High-Fi)",
                subtitle = "Clear American male lecture voice · high fidelity",
                languages = "en-US",
                voicesCount = 1,
                sizeMb = 115,
                kind = VoicePackKind.PIPER,
                license = "MIT",
                url = "$BASE/vits-piper-en_US-ryan-high.zip"
            ),
            VoicePackSpec(
                id = "vits-piper-en_US-ljspeech-high",
                name = "Piper LJSpeech (US Female High-Fi)",
                subtitle = "Warm audiobook-style narration · high fidelity",
                languages = "en-US",
                voicesCount = 1,
                sizeMb = 115,
                kind = VoicePackKind.PIPER,
                license = "Public Domain",
                url = "$BASE/vits-piper-en_US-ljspeech-high.zip"
            ),
            VoicePackSpec(
                id = "vits-piper-en_US-john-medium",
                name = "Piper John (US Male)",
                subtitle = "Balanced American male voice · fast CPU synthesis",
                languages = "en-US",
                voicesCount = 1,
                sizeMb = 67,
                kind = VoicePackKind.PIPER,
                license = "Public Domain",
                url = "$BASE/vits-piper-en_US-john-medium.zip"
            ),
            VoicePackSpec(
                id = "vits-piper-en_GB-alba-medium",
                name = "Piper Alba (UK Clear)",
                subtitle = "Expressive Scottish/UK voice · fast CPU synthesis",
                languages = "en-GB",
                voicesCount = 1,
                sizeMb = 67,
                kind = VoicePackKind.PIPER,
                license = "CC BY 4.0",
                url = "$BASE/vits-piper-en_GB-alba-medium.zip"
            )
        )

        fun findById(id: String): VoicePackSpec? = catalog.firstOrNull { it.id == id }
    }
}
