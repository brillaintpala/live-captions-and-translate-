package com.voxlive.captions.ui.state

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voxlive.captions.VoxLiveApp
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.CaptureStatus
import com.voxlive.captions.data.model.DisplayMode
import com.voxlive.captions.data.model.GlossaryEntry
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.data.model.RuntimeState
import com.voxlive.captions.data.model.SpeechEngineMode
import com.voxlive.captions.data.model.ThemeStyle
import com.voxlive.captions.data.model.TranscriptSession
import com.voxlive.captions.data.model.TranslationMode
import com.voxlive.captions.data.model.VoskDownloadState
import com.voxlive.captions.data.model.VoskModelSpec
import com.voxlive.captions.engine.text.ExportFormat
import com.voxlive.captions.engine.text.TranscriptExporter
import com.voxlive.captions.service.CaptionForegroundService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class ConversationMessage(
    val id: String = UUID.randomUUID().toString(),
    val fromSideA: Boolean,
    val sourceLang: String,
    val targetLang: String,
    val original: String,
    val translated: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val latencyMs: Long = 0L
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VoxLiveApp

    val settings: StateFlow<AppSettings> = app.currentSettings
    val runtimeState: StateFlow<RuntimeState> = app.runtimeState
    val sessions: StateFlow<List<TranscriptSession>> = app.sessionRepository.sessions
    val voskInstalledIds: StateFlow<Set<String>> = app.voskModelManager.installedModelIds
    val voskDownloads: StateFlow<Map<String, VoskDownloadState>> = app.voskModelManager.downloads

    private val _mlKitDownloaded = MutableStateFlow<Set<String>>(emptySet())
    val mlKitDownloaded: StateFlow<Set<String>> = _mlKitDownloaded.asStateFlow()

    private val _mlKitBusy = MutableStateFlow<Set<String>>(emptySet())
    val mlKitBusy: StateFlow<Set<String>> = _mlKitBusy.asStateFlow()

    private val _quickInput = MutableStateFlow("")
    val quickInput: StateFlow<String> = _quickInput.asStateFlow()

    private val _quickOutput = MutableStateFlow("")
    val quickOutput: StateFlow<String> = _quickOutput.asStateFlow()

    private val _quickTranslating = MutableStateFlow(false)
    val quickTranslating: StateFlow<Boolean> = _quickTranslating.asStateFlow()

    private val _conversation = MutableStateFlow<List<ConversationMessage>>(emptyList())
    val conversation: StateFlow<List<ConversationMessage>> = _conversation.asStateFlow()

    private val _activeConverseSide = MutableStateFlow<Boolean?>(null) // true = A, false = B
    val activeConverseSide: StateFlow<Boolean?> = _activeConverseSide.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val voskJobs = mutableMapOf<String, Job>()

    init {
        refreshMlKitModels()
    }

    fun refreshMlKitModels() {
        viewModelScope.launch {
            _mlKitDownloaded.value = app.mlKitTranslator.getDownloadedModels()
        }
    }

    fun downloadMlKitModel(langCode: String) {
        if (_mlKitBusy.value.contains(langCode)) return
        _mlKitBusy.update { it + langCode }
        viewModelScope.launch {
            val result = app.mlKitTranslator.downloadModel(langCode, requireWifi = false)
            _mlKitBusy.update { it - langCode }
            refreshMlKitModels()
            val name = LanguageCatalog.findByCode(langCode).name
            notify(
                if (result.isSuccess) "$name offline pack ready"
                else "Download failed: ${result.exceptionOrNull()?.message ?: "check internet"}"
            )
        }
    }

    fun deleteMlKitModel(langCode: String) {
        if (_mlKitBusy.value.contains(langCode)) return
        _mlKitBusy.update { it + langCode }
        viewModelScope.launch {
            app.mlKitTranslator.deleteModel(langCode)
            _mlKitBusy.update { it - langCode }
            refreshMlKitModels()
            notify("${LanguageCatalog.findByCode(langCode).name} offline pack removed")
        }
    }

    fun downloadVoskModel(spec: VoskModelSpec) {
        voskJobs[spec.id]?.cancel()
        voskJobs[spec.id] = viewModelScope.launch {
            val result = app.voskModelManager.downloadAndInstall(spec)
            if (result.isSuccess) {
                notify("${spec.displayName} Vosk offline model ready!")
            } else {
                notify("Vosk download failed: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun cancelVoskDownload(modelId: String) {
        voskJobs.remove(modelId)?.cancel()
        app.voskModelManager.cancelDownload(modelId)
    }

    fun deleteVoskModel(spec: VoskModelSpec) {
        app.voskModelManager.deleteModel(spec.id)
        notify("${spec.displayName} Vosk model deleted")
    }

    fun totalVoskStorageMb(): Int = app.voskModelManager.totalInstalledSizeMb()

    // Settings updates
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            app.settingsRepository.update(transform)
        }
    }

    fun setSourceLang(code: String) {
        updateSettings { s ->
            val favs = if (code != LanguageCatalog.AUTO_DETECT_CODE) {
                (listOf(LanguageCatalog.baseLangCode(code)) + s.favoriteLangs).distinct().take(12)
            } else s.favoriteLangs
            s.copy(sourceLang = code, favoriteLangs = favs)
        }
    }

    fun setTargetLang(code: String) {
        updateSettings { s ->
            val favs = (listOf(LanguageCatalog.baseLangCode(code)) + s.favoriteLangs).distinct().take(12)
            s.copy(targetLang = code, favoriteLangs = favs)
        }
    }

    fun swapLanguages() {
        val current = settings.value
        if (current.sourceLang == LanguageCatalog.AUTO_DETECT_CODE) {
            notify("Pick a specific source language to swap")
            return
        }
        updateSettings { s -> s.copy(sourceLang = s.targetLang, targetLang = s.sourceLang) }
    }

    fun setSpeechEngine(mode: SpeechEngineMode) = updateSettings { it.copy(speechEngine = mode) }
    fun setAudioSource(mode: AudioSourceMode) = updateSettings { it.copy(audioSource = mode) }
    fun setTranslationMode(mode: TranslationMode) = updateSettings { it.copy(translationMode = mode) }
    fun setDisplayMode(mode: DisplayMode) = updateSettings { it.copy(displayMode = mode) }
    fun setThemeStyle(style: ThemeStyle) = updateSettings { it.copy(themeStyle = style) }

    fun addGlossaryEntry(find: String, replace: String) {
        val f = find.trim()
        val r = replace.trim()
        if (f.isEmpty()) return
        updateSettings { s ->
            val filtered = s.glossary.filterNot { it.find.equals(f, ignoreCase = true) }
            s.copy(glossary = filtered + GlossaryEntry(f, r))
        }
    }

    fun removeGlossaryEntry(find: String) {
        updateSettings { s ->
            s.copy(glossary = s.glossary.filterNot { it.find.equals(find, ignoreCase = true) })
        }
    }

    // Live caption service commands
    fun startLiveService() {
        CaptionForegroundService.sendAction(app, CaptionForegroundService.ACTION_START)
    }

    fun startYouTubeOverlayService() {
        CaptionForegroundService.sendAction(app, CaptionForegroundService.ACTION_START_YOUTUBE_MODE)
    }

    fun launchYouTubeApp() {
        val pm = app.packageManager
        val launchIntent = pm.getLaunchIntentForPackage("com.google.android.youtube")
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(launchIntent) }
                .onFailure { notify("Open YouTube — captions will float on top") }
        } else {
            val webIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://m.youtube.com")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { app.startActivity(webIntent) }
                .onFailure { notify("Open any video app — captions will float on top") }
        }
    }

    fun pauseLiveService() {
        CaptionForegroundService.sendAction(app, CaptionForegroundService.ACTION_PAUSE)
    }

    fun resumeLiveService() {
        CaptionForegroundService.sendAction(app, CaptionForegroundService.ACTION_RESUME)
    }

    fun stopLiveService() {
        CaptionForegroundService.sendAction(app, CaptionForegroundService.ACTION_STOP)
    }

    fun toggleOverlay() {
        val status = runtimeState.value.status
        if (status == CaptureStatus.IDLE) {
            startLiveService()
        }
        CaptionForegroundService.sendAction(app, CaptionForegroundService.ACTION_TOGGLE_OVERLAY)
    }

    fun cycleSpeaker() {
        app.runtimeState.update {
            it.copy(currentSpeakerIndex = (it.currentSpeakerIndex + 1) % 4)
        }
    }

    fun clearLiveFeed() {
        app.runtimeState.update {
            it.copy(segments = emptyList(), partialOriginal = "", partialTranslated = "", errorMessage = null)
        }
    }

    fun dismissError() {
        app.runtimeState.update { it.copy(errorMessage = null) }
    }

    fun toggleStarLiveSegment(segmentId: String) {
        val sessionId = runtimeState.value.activeSessionId
        app.runtimeState.update { state ->
            state.copy(
                segments = state.segments.map { seg ->
                    if (seg.id == segmentId) seg.copy(isStarred = !seg.isStarred) else seg
                }
            )
        }
        if (sessionId.isNotBlank()) {
            viewModelScope.launch {
                app.sessionRepository.toggleStar(sessionId, segmentId)
            }
        }
    }

    // Quick type-and-translate
    fun onQuickInputChange(value: String) {
        _quickInput.value = value
    }

    fun translateQuickInput() {
        val text = _quickInput.value.trim()
        if (text.isEmpty()) return
        val s = settings.value
        _quickTranslating.value = true
        viewModelScope.launch {
            val res = app.translationCoordinator.translate(
                text = text,
                sourceLang = s.sourceLang,
                targetLang = s.targetLang,
                settings = s,
                isPartial = false
            )
            _quickTranslating.value = false
            _quickOutput.value = res.text.ifBlank { res.error ?: "" }
            if (res.text.isNotBlank()) {
                val seg = CaptionSegment(
                    originalText = text,
                    translatedText = res.text,
                    sourceLang = res.detectedLang.ifBlank { s.sourceLang },
                    targetLang = s.targetLang,
                    latencyMs = res.latencyMs,
                    translationEngine = res.engine,
                    speaker = "Typed"
                )
                app.runtimeState.update { st ->
                    st.copy(
                        segments = (st.segments + seg).takeLast(600),
                        lastLatencyMs = res.latencyMs,
                        activeTranslationEngine = res.engine
                    )
                }
            }
        }
    }

    fun clearQuickTranslate() {
        _quickInput.value = ""
        _quickOutput.value = ""
    }

    // Dual-speaker conversation mode
    fun setActiveConverseSide(fromSideA: Boolean?) {
        _activeConverseSide.value = fromSideA
    }

    fun submitConversationUtterance(fromSideA: Boolean, spokenText: String) {
        val clean = spokenText.trim()
        if (clean.isEmpty()) return
        val s = settings.value
        val src = if (fromSideA) s.sourceLang else s.targetLang
        val tgt = if (fromSideA) s.targetLang else s.sourceLang
        val effectiveSrc = if (src == LanguageCatalog.AUTO_DETECT_CODE) "auto" else src
        viewModelScope.launch {
            val res = app.translationCoordinator.translate(
                text = clean,
                sourceLang = effectiveSrc,
                targetLang = tgt,
                settings = s,
                isPartial = false
            )
            val msg = ConversationMessage(
                fromSideA = fromSideA,
                sourceLang = res.detectedLang.ifBlank { src },
                targetLang = tgt,
                original = clean,
                translated = res.text.ifBlank { res.error ?: clean },
                latencyMs = res.latencyMs
            )
            _conversation.update { it + msg }
            if (s.ttsAutoSpeakConverse && res.text.isNotBlank()) {
                app.ttsSpeaker.speak(
                    text = res.text,
                    langCode = tgt,
                    speechRate = s.ttsSpeechRate,
                    pitch = s.ttsPitch,
                    flush = true
                )
            }
        }
    }

    fun clearConversation() {
        _conversation.value = emptyList()
    }

    // TTS & clipboard & share
    fun speak(text: String, langCode: String) {
        val s = settings.value
        app.ttsSpeaker.speak(text, langCode, s.ttsSpeechRate, s.ttsPitch, flush = true)
    }

    fun stopSpeaking() = app.ttsSpeaker.stop()

    fun copyText(text: String) {
        val cb = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("VoxLive Caption", text))
        notify("Copied to clipboard")
    }

    fun shareText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        app.startActivity(Intent.createChooser(intent, "Share caption").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
    }

    // Session history management
    fun renameSession(sessionId: String, title: String) {
        viewModelScope.launch { app.sessionRepository.renameSession(sessionId, title) }
    }

    fun toggleStarInSession(sessionId: String, segmentId: String) {
        viewModelScope.launch { app.sessionRepository.toggleStar(sessionId, segmentId) }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            app.sessionRepository.deleteSession(sessionId)
            notify("Session deleted")
        }
    }

    fun clearAllSessions() {
        viewModelScope.launch {
            app.sessionRepository.clearAll()
            notify("History cleared")
        }
    }

    fun clearTranslationCache() {
        app.translationCoordinator.clearCache()
        notify("Translation cache cleared")
    }

    suspend fun translateDirectText(
        text: String,
        sourceLang: String,
        targetLang: String
    ): String {
        val res = app.translationCoordinator.translate(
            text = text,
            sourceLang = sourceLang,
            targetLang = targetLang,
            settings = settings.value,
            isPartial = false
        )
        return res.text
    }

    fun saveSession(session: TranscriptSession) {
        viewModelScope.launch {
            app.sessionRepository.upsertSession(session)
            notify("Saved \"${session.title}\" to History")
        }
    }

    fun getBestVoskModelDir(langCode: String): java.io.File? {
        return app.voskModelManager.getBestInstalledForLang(langCode)?.first
            ?: app.voskModelManager.getBestInstalledForLang("auto")?.first
    }

    fun buildLiveSessionSnapshot(): TranscriptSession? {
        val segs = runtimeState.value.segments
        if (segs.isEmpty()) return null
        val s = settings.value
        return TranscriptSession(
            id = runtimeState.value.activeSessionId.ifBlank { UUID.randomUUID().toString() },
            title = segs.first().originalText.take(36).trim().ifEmpty { "Live Captions" },
            createdAtMs = segs.first().timestampMs,
            updatedAtMs = System.currentTimeMillis(),
            sourceLang = s.sourceLang,
            targetLang = s.targetLang,
            audioSource = s.audioSource,
            segments = segs
        )
    }

    fun exportAndShareSession(
        session: TranscriptSession,
        format: ExportFormat,
        includeOriginal: Boolean = true,
        includeTranslated: Boolean = true
    ) {
        runCatching {
            val content = TranscriptExporter.export(session, format, includeOriginal, includeTranslated)
            val safeName = session.title.replace(Regex("[^a-zA-Z0-9_-]+"), "_").take(32).ifBlank { "voxlive" }
            val dir = File(app.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(dir, "${safeName}.${format.extension}")
            outFile.writeText(content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${session.title} (${format.extension.uppercase()})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(Intent.createChooser(intent, "Export ${format.label}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }.onFailure { err ->
            notify("Export failed: ${err.message}")
        }
    }

    fun notify(message: String) {
        _toastMessage.value = message
        Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
