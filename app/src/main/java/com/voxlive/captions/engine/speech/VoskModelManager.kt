package com.voxlive.captions.engine.speech

import android.content.Context
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.data.model.VoskDownloadState
import com.voxlive.captions.data.model.VoskModelSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

class VoskModelManager(context: Context) {

    private val rootDir = File(context.noBackupFilesDir, "vosk_models").apply { mkdirs() }
    private val activeConnections = ConcurrentHashMap<String, HttpURLConnection>()

    private val _installedModelIds = MutableStateFlow<Set<String>>(emptySet())
    val installedModelIds: StateFlow<Set<String>> = _installedModelIds.asStateFlow()

    private val _downloads = MutableStateFlow<Map<String, VoskDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, VoskDownloadState>> = _downloads.asStateFlow()

    init {
        refreshInstalled()
    }

    fun refreshInstalled() {
        val ids = rootDir.listFiles()
            ?.filter { it.isDirectory && isValidModelDir(it) }
            ?.map { it.name }
            ?.toSet()
            ?: emptySet()
        _installedModelIds.value = ids
    }

    fun getInstalledDirForLang(langCode: String): File? {
        val spec = LanguageCatalog.findVoskModelForLang(langCode) ?: return null
        val dir = File(rootDir, spec.id)
        return if (isValidModelDir(dir)) dir else null
    }

    /**
     * Resolves the best installed Vosk offline model for the requested language:
     * exact match -> base language match -> installed English model -> any installed model
     * (useful when source language is set to "auto" during YouTube App Audio capture).
     */
    fun getBestInstalledForLang(langCode: String): Pair<File, VoskModelSpec?>? {
        if (langCode != LanguageCatalog.AUTO_DETECT_CODE) {
            val exact = LanguageCatalog.findVoskModelForLang(langCode)
            if (exact != null) {
                val dir = File(rootDir, exact.id)
                if (isValidModelDir(dir)) return dir to exact
            }
            return null
        }
        // Auto-detect mode: prefer English US, then English India, then any installed pack
        val preferredIds = listOf("vosk-model-small-en-us-0.15", "vosk-model-small-en-in-0.4")
        for (id in preferredIds) {
            val dir = File(rootDir, id)
            if (isValidModelDir(dir)) {
                return dir to LanguageCatalog.voskModels.firstOrNull { it.id == id }
            }
        }
        val firstInstalled = rootDir.listFiles()?.firstOrNull { it.isDirectory && isValidModelDir(it) }
            ?: return null
        val spec = LanguageCatalog.voskModels.firstOrNull { it.id == firstInstalled.name }
        return firstInstalled to spec
    }

    fun getInstalledDirById(modelId: String): File? {
        val dir = File(rootDir, modelId)
        return if (isValidModelDir(dir)) dir else null
    }

    fun totalInstalledSizeMb(): Int {
        val ids = _installedModelIds.value
        return LanguageCatalog.voskModels.filter { it.id in ids }.sumOf { it.sizeMb }
    }

    fun cancelDownload(modelId: String) {
        activeConnections.remove(modelId)?.disconnect()
        _downloads.update { it - modelId }
    }

    suspend fun downloadAndInstall(spec: VoskModelSpec): Result<File> = withContext(Dispatchers.IO) {
        val zipFile = File(rootDir, "${spec.id}.zip.part")
        val targetDir = File(rootDir, spec.id)
        val stageDir = File(rootDir, "${spec.id}.extracting")

        _downloads.update {
            it + (spec.id to VoskDownloadState(modelId = spec.id, progress = 0f, isDownloading = true))
        }

        try {
            val conn = (URL(spec.url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "VoxLiveAndroid/1.0")
            }
            activeConnections[spec.id] = conn
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Download failed (HTTP $code)")
            }

            val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: (spec.sizeMb * 1_048_576L)
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(zipFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var lastEmit = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 120L) {
                            lastEmit = now
                            val frac = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
                            _downloads.update {
                                it + (spec.id to VoskDownloadState(spec.id, progress = frac, isDownloading = true))
                            }
                        }
                    }
                }
            }
            activeConnections.remove(spec.id)?.disconnect()

            _downloads.update {
                it + (spec.id to VoskDownloadState(spec.id, progress = 1f, isExtracting = true))
            }

            if (stageDir.exists()) stageDir.deleteRecursively()
            stageDir.mkdirs()

            safeUnzip(zipFile, stageDir)
            zipFile.delete()

            // Vosk ZIP archives contain a single top-level folder matching spec.id
            val innerDir = stageDir.listFiles()?.firstOrNull { it.isDirectory && isValidModelDir(it) }
                ?: if (isValidModelDir(stageDir)) stageDir
                else throw IllegalStateException("Archive did not contain a valid Vosk model")

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!innerDir.renameTo(targetDir)) {
                innerDir.copyRecursively(targetDir, overwrite = true)
            }
            if (stageDir.exists()) stageDir.deleteRecursively()

            refreshInstalled()
            _downloads.update { it - spec.id }
            Result.success(targetDir)
        } catch (e: CancellationException) {
            cleanupTemp(zipFile, stageDir)
            _downloads.update { it - spec.id }
            throw e
        } catch (e: Exception) {
            cleanupTemp(zipFile, stageDir)
            _downloads.update {
                it + (spec.id to VoskDownloadState(spec.id, error = e.message ?: "Download failed"))
            }
            Result.failure(e)
        } finally {
            activeConnections.remove(spec.id)?.disconnect()
        }
    }

    fun deleteModel(modelId: String): Boolean {
        val dir = File(rootDir, modelId)
        val ok = if (dir.exists()) dir.deleteRecursively() else true
        refreshInstalled()
        return ok
    }

    private fun cleanupTemp(zipFile: File, stageDir: File) {
        if (zipFile.exists()) zipFile.delete()
        if (stageDir.exists()) stageDir.deleteRecursively()
    }

    private fun isValidModelDir(dir: File): Boolean {
        if (!dir.isDirectory) return false
        return File(dir, "am").isDirectory || File(dir, "conf").isDirectory
    }

    companion object {
        /**
         * Safely extracts a ZIP archive protecting against Zip Slip path traversal attacks.
         */
        fun resolveSafeZipEntry(destDir: File, entryName: String): File {
            val canonicalDest = destDir.canonicalFile
            val candidate = File(canonicalDest, entryName).canonicalFile
            val destPrefix = canonicalDest.path + File.separator
            if (candidate.path != canonicalDest.path && !candidate.path.startsWith(destPrefix)) {
                throw SecurityException("Blocked unsafe ZIP entry path: $entryName")
            }
            return candidate
        }

        private fun safeUnzip(zipFile: File, destDir: File) {
            val buffer = ByteArray(16 * 1024)
            ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val outFile = resolveSafeZipEntry(destDir, entry.name)
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                fos.write(buffer, 0, read)
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
    }
}
