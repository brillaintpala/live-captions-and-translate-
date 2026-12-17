package com.voxlive.captions.data.storage

import android.content.Context
import com.voxlive.captions.engine.ai.CutSegment
import com.voxlive.captions.engine.ai.LectureCutterEngine
import com.voxlive.captions.engine.youtube.SubtitleCue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class RecentVideoEntry(
    val videoKey: String,
    val url: String,
    val title: String,
    val uploaderName: String = "",
    val durationSec: Long = 0L,
    val lastPositionMs: Long = 0L,
    val isLocalFile: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class ActiveAppState(
    val lastScreen: String = "MAIN", // "MAIN" | "PLAYER"
    val lastTab: String = "LIVE",
    val lastVideoUrl: String = "",
    val lastIsLocalFile: Boolean = false
)

data class CachedVideoMeta(
    val videoKey: String,
    val lastPositionMs: Long = 0L,
    val cues: List<SubtitleCue> = emptyList(),
    val translations: Map<String, String> = emptyMap(),
    val cuts: List<CutSegment> = emptyList()
)

/**
 * Persistent studio session store in `filesDir/video_studio_state/` (survives closing/reopening app!).
 * - Restores the exact video, timestamp, captions, translations, and BLUE lecture cuts without refreshing
 * - Keeps a clean Recent Videos list of ONLY links/files the user pasted or opened (zero feed clutter)
 */
class VideoSessionStore(context: Context) {

    private val rootDir = File(context.filesDir, "video_studio_state").apply { mkdirs() }
    private val activeFile = File(rootDir, "active_state.json")
    private val recentsFile = File(rootDir, "recent_videos.json")
    private val metaDir = File(rootDir, "meta").apply { mkdirs() }

    private val _recents = MutableStateFlow<List<RecentVideoEntry>>(emptyList())
    val recents: StateFlow<List<RecentVideoEntry>> = _recents.asStateFlow()

    init {
        _recents.value = loadRecents()
    }

    fun loadActiveState(): ActiveAppState = runCatching {
        if (!activeFile.exists()) return@runCatching ActiveAppState()
        val o = JSONObject(activeFile.readText(Charsets.UTF_8))
        ActiveAppState(
            lastScreen = o.optString("lastScreen", "MAIN"),
            lastTab = o.optString("lastTab", "LIVE"),
            lastVideoUrl = o.optString("lastVideoUrl", ""),
            lastIsLocalFile = o.optBoolean("lastIsLocalFile", false)
        )
    }.getOrDefault(ActiveAppState())

    fun saveActiveState(state: ActiveAppState) {
        runCatching {
            val o = JSONObject().apply {
                put("lastScreen", state.lastScreen)
                put("lastTab", state.lastTab)
                put("lastVideoUrl", state.lastVideoUrl)
                put("lastIsLocalFile", state.lastIsLocalFile)
            }
            activeFile.writeText(o.toString(), Charsets.UTF_8)
        }
    }

    fun upsertRecent(entry: RecentVideoEntry) {
        val next = (listOf(entry.copy(updatedAtMs = System.currentTimeMillis())) +
            _recents.value.filterNot { it.videoKey == entry.videoKey })
            .take(15)
        _recents.value = next
        saveRecents(next)
    }

    fun updateRecentPosition(videoKey: String, posMs: Long, durationSec: Long) {
        val cur = _recents.value
        val idx = cur.indexOfFirst { it.videoKey == videoKey }
        if (idx < 0) return
        val updated = cur[idx].copy(
            lastPositionMs = posMs.coerceAtLeast(0L),
            durationSec = if (durationSec > 0L) durationSec else cur[idx].durationSec,
            updatedAtMs = System.currentTimeMillis()
        )
        val next = cur.toMutableList().apply { set(idx, updated) }
        _recents.value = next
        saveRecents(next)
    }

    fun removeRecent(videoKey: String) {
        val next = _recents.value.filterNot { it.videoKey == videoKey }
        _recents.value = next
        saveRecents(next)
        runCatching { File(metaDir, "$videoKey.json").delete() }
    }

    fun loadMeta(videoKey: String): CachedVideoMeta? = runCatching {
        val f = File(metaDir, "$videoKey.json")
        if (!f.exists()) return@runCatching null
        val o = JSONObject(f.readText(Charsets.UTF_8))
        val cuesArr = o.optJSONArray("cues") ?: JSONArray()
        val cues = buildList {
            for (i in 0 until cuesArr.length()) {
                val c = cuesArr.optJSONObject(i) ?: continue
                add(
                    SubtitleCue(
                        index = c.optInt("i", i),
                        startMs = c.optLong("s", 0L),
                        endMs = c.optLong("e", 0L),
                        text = c.optString("t", "")
                    )
                )
            }
        }
        val trObj = o.optJSONObject("tr") ?: JSONObject()
        val trMap = buildMap<String, String> {
            val keys = trObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, trObj.optString(k))
            }
        }
        val cutsArr = o.optJSONArray("cuts") ?: JSONArray()
        val cuts = buildList {
            for (i in 0 until cutsArr.length()) {
                val c = cutsArr.optJSONObject(i) ?: continue
                add(
                    CutSegment(
                        id = c.optString("id", "c_$i"),
                        startMs = c.optLong("s", 0L),
                        endMs = c.optLong("e", 0L),
                        category = c.optString("cat", "chitchat"),
                        label = c.optString("lbl", "Non-lecture"),
                        reason = c.optString("rsn", ""),
                        source = c.optString("src", "Saved"),
                        isCut = c.optBoolean("cut", true)
                    )
                )
            }
        }
        CachedVideoMeta(
            videoKey = videoKey,
            lastPositionMs = o.optLong("pos", 0L),
            cues = cues,
            translations = trMap,
            cuts = cuts
        )
    }.getOrNull()

    fun saveMeta(
        videoKey: String,
        lastPositionMs: Long,
        cues: List<SubtitleCue>,
        translations: Map<String, String>,
        cuts: List<CutSegment>
    ) {
        runCatching {
            val o = JSONObject()
            o.put("pos", lastPositionMs.coerceAtLeast(0L))
            val cuesArr = JSONArray()
            cues.take(4000).forEach { c ->
                cuesArr.put(
                    JSONObject().put("i", c.index).put("s", c.startMs).put("e", c.endMs).put("t", c.text)
                )
            }
            o.put("cues", cuesArr)
            val trObj = JSONObject()
            translations.entries.take(4000).forEach { (k, v) -> trObj.put(k, v) }
            o.put("tr", trObj)
            val cutsArr = JSONArray()
            cuts.take(400).forEach { c ->
                cutsArr.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("s", c.startMs)
                        .put("e", c.endMs)
                        .put("cat", c.category)
                        .put("lbl", c.label)
                        .put("rsn", c.reason)
                        .put("src", c.source)
                        .put("cut", c.isCut)
                )
            }
            o.put("cuts", cutsArr)
            File(metaDir, "$videoKey.json").writeText(o.toString(), Charsets.UTF_8)
        }
    }

    private fun loadRecents(): List<RecentVideoEntry> = runCatching {
        if (!recentsFile.exists()) return@runCatching emptyList()
        val arr = JSONArray(recentsFile.readText(Charsets.UTF_8))
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                val key = o.optString("key")
                if (url.isBlank() || key.isBlank()) continue
                add(
                    RecentVideoEntry(
                        videoKey = key,
                        url = url,
                        title = o.optString("title", "Video"),
                        uploaderName = o.optString("uploader", ""),
                        durationSec = o.optLong("dur", 0L),
                        lastPositionMs = o.optLong("pos", 0L),
                        isLocalFile = o.optBoolean("local", false),
                        updatedAtMs = o.optLong("ts", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun saveRecents(items: List<RecentVideoEntry>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { e ->
                arr.put(
                    JSONObject()
                        .put("key", e.videoKey)
                        .put("url", e.url)
                        .put("title", e.title)
                        .put("uploader", e.uploaderName)
                        .put("dur", e.durationSec)
                        .put("pos", e.lastPositionMs)
                        .put("local", e.isLocalFile)
                        .put("ts", e.updatedAtMs)
                )
            }
            recentsFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    companion object {
        fun videoKeyFor(urlOrUri: String): String {
            val ytId = LectureCutterEngine.extractYouTubeVideoId(urlOrUri)
            if (!ytId.isNullOrBlank()) return "yt_$ytId"
            val digest = MessageDigest.getInstance("SHA-256").digest(urlOrUri.toByteArray(Charsets.UTF_8))
            val hex = digest.take(6).joinToString("") { "%02x".format(it) }
            return "vid_$hex"
        }
    }
}
