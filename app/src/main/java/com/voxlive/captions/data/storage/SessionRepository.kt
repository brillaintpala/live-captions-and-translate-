package com.voxlive.captions.data.storage

import android.content.Context
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.TranscriptSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class SessionRepository(context: Context) {

    private val storageFile = File(context.filesDir, "voxlive_sessions.json")
    private val tempFile = File(context.filesDir, "voxlive_sessions.json.tmp")
    private val mutex = Mutex()

    private val _sessions = MutableStateFlow<List<TranscriptSession>>(emptyList())
    val sessions: StateFlow<List<TranscriptSession>> = _sessions.asStateFlow()

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!storageFile.exists()) {
                _sessions.value = emptyList()
                return@withLock
            }
            val parsed = runCatching {
                decodeSessions(storageFile.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
            _sessions.value = parsed.sortedByDescending { it.updatedAtMs }
        }
    }

    suspend fun upsertSession(session: TranscriptSession) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _sessions.value.toMutableList()
            val idx = current.indexOfFirst { it.id == session.id }
            if (idx >= 0) {
                current[idx] = session
            } else {
                current.add(0, session)
            }
            // Keep up to 200 most recent sessions to stay lightning fast
            val trimmed = current.sortedByDescending { it.updatedAtMs }.take(200)
            _sessions.value = trimmed
            persistLocked(trimmed)
        }
    }

    suspend fun renameSession(sessionId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return@withContext
        mutex.withLock {
            val updated = _sessions.value.map {
                if (it.id == sessionId) it.copy(title = clean, updatedAtMs = System.currentTimeMillis()) else it
            }.sortedByDescending { it.updatedAtMs }
            _sessions.value = updated
            persistLocked(updated)
        }
    }

    suspend fun toggleStar(sessionId: String, segmentId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = _sessions.value.map { session ->
                if (session.id != sessionId) session
                else session.copy(
                    segments = session.segments.map { seg ->
                        if (seg.id == segmentId) seg.copy(isStarred = !seg.isStarred) else seg
                    },
                    updatedAtMs = System.currentTimeMillis()
                )
            }
            _sessions.value = updated
            persistLocked(updated)
        }
    }

    suspend fun deleteSession(sessionId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = _sessions.value.filterNot { it.id == sessionId }
            _sessions.value = updated
            persistLocked(updated)
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            _sessions.value = emptyList()
            if (storageFile.exists()) storageFile.delete()
        }
    }

    private fun persistLocked(list: List<TranscriptSession>) {
        runCatching {
            val payload = encodeSessions(list)
            tempFile.writeText(payload, Charsets.UTF_8)
            if (!tempFile.renameTo(storageFile)) {
                storageFile.writeText(payload, Charsets.UTF_8)
                tempFile.delete()
            }
        }
    }

    companion object {
        fun encodeSessions(sessions: List<TranscriptSession>): String {
            val arr = JSONArray()
            for (session in sessions) {
                val obj = JSONObject()
                obj.put("id", session.id)
                obj.put("title", session.title)
                obj.put("createdAtMs", session.createdAtMs)
                obj.put("updatedAtMs", session.updatedAtMs)
                obj.put("sourceLang", session.sourceLang)
                obj.put("targetLang", session.targetLang)
                obj.put("audioSource", session.audioSource.name)
                val segArr = JSONArray()
                for (seg in session.segments) {
                    val s = JSONObject()
                    s.put("id", seg.id)
                    s.put("originalText", seg.originalText)
                    s.put("translatedText", seg.translatedText)
                    s.put("sourceLang", seg.sourceLang)
                    s.put("targetLang", seg.targetLang)
                    s.put("timestampMs", seg.timestampMs)
                    s.put("durationMs", seg.durationMs)
                    s.put("speaker", seg.speaker)
                    s.put("speakerIndex", seg.speakerIndex)
                    s.put("isStarred", seg.isStarred)
                    s.put("latencyMs", seg.latencyMs)
                    s.put("translationEngine", seg.translationEngine)
                    s.put("soundTag", seg.soundTag)
                    segArr.put(s)
                }
                obj.put("segments", segArr)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeSessions(raw: String): List<TranscriptSession> {
            val arr = JSONArray(raw)
            val result = ArrayList<TranscriptSession>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val segArr = obj.optJSONArray("segments") ?: JSONArray()
                val segs = ArrayList<CaptionSegment>(segArr.length())
                for (j in 0 until segArr.length()) {
                    val s = segArr.getJSONObject(j)
                    segs.add(
                        CaptionSegment(
                            id = s.optString("id"),
                            originalText = s.optString("originalText"),
                            translatedText = s.optString("translatedText"),
                            sourceLang = s.optString("sourceLang", "en"),
                            targetLang = s.optString("targetLang", "es"),
                            timestampMs = s.optLong("timestampMs", 0L),
                            durationMs = s.optLong("durationMs", 2200L),
                            speaker = s.optString("speaker", "Speaker 1"),
                            speakerIndex = s.optInt("speakerIndex", 0),
                            isStarred = s.optBoolean("isStarred", false),
                            latencyMs = s.optLong("latencyMs", 0L),
                            translationEngine = s.optString("translationEngine", ""),
                            soundTag = s.optString("soundTag", "")
                        )
                    )
                }
                val audioName = obj.optString("audioSource", AudioSourceMode.MICROPHONE.name)
                val audio = runCatching { AudioSourceMode.valueOf(audioName) }
                    .getOrDefault(AudioSourceMode.MICROPHONE)
                result.add(
                    TranscriptSession(
                        id = obj.optString("id"),
                        title = obj.optString("title", "Caption Session"),
                        createdAtMs = obj.optLong("createdAtMs", 0L),
                        updatedAtMs = obj.optLong("updatedAtMs", 0L),
                        sourceLang = obj.optString("sourceLang", "en"),
                        targetLang = obj.optString("targetLang", "es"),
                        audioSource = audio,
                        segments = segs
                    )
                )
            }
            return result
        }
    }
}
