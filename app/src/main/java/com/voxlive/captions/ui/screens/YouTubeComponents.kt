package com.voxlive.captions.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.engine.text.TranscriptExporter
import com.voxlive.captions.engine.youtube.ExtractedCaptionTrack
import com.voxlive.captions.engine.youtube.ExtractedMedia
import com.voxlive.captions.engine.youtube.NewPipeYouTubeEngine
import com.voxlive.captions.engine.youtube.RemoteThumbnail
import com.voxlive.captions.engine.youtube.SubtitleCue
import com.voxlive.captions.engine.youtube.YouTubeComment
import com.voxlive.captions.engine.youtube.YouTubeVideoCard
import com.voxlive.captions.ui.theme.LucideIcons
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Authentic YouTube dark palette
internal object YtColors {
    val Bg = Color(0xFF0F0F0F)
    val Surface = Color(0xFF1A1A1A)
    val Pill = Color(0xFF272727)
    val PillActive = Color(0xFFF1F1F1)
    val Divider = Color(0xFF282828)
    val TextPrimary = Color(0xFFF1F1F1)
    val TextSecondary = Color(0xFFAAAAAA)
    val Red = Color(0xFFFF0033)
    val Blue = Color(0xFF3EA6FF)
}

internal val YT_SUBTITLE_SWATCHES = listOf(
    "#FFFFFF" to "White",
    "#FDE68A" to "Yellow",
    "#D4D4D8" to "Silver",
    "#86EFAC" to "Green",
    "#7DD3FC" to "Sky",
    "#FDA4AF" to "Rose"
)

internal fun parseYtColor(hex: String, fallback: Color = Color.White): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

@Composable
internal fun AvatarCircle(
    url: String?,
    fallbackName: String,
    sizeDp: Int = 34
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(YtColors.Pill),
        contentAlignment = Alignment.Center
    ) {
        if (!url.isNullOrBlank()) {
            RemoteThumbnail(
                url = url,
                contentDescription = fallbackName,
                modifier = Modifier.size(sizeDp.dp),
                placeholderColor = YtColors.Pill
            )
        } else {
            Text(
                text = fallbackName.trim().firstOrNull()?.uppercase() ?: "?",
                fontSize = (sizeDp * 0.4f).sp,
                fontWeight = FontWeight.Medium,
                color = YtColors.TextPrimary
            )
        }
    }
}

@Composable
internal fun YtFeedVideoCard(
    video: YouTubeVideoCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color(0xFF1A1A1A))
        ) {
            RemoteThumbnail(
                url = video.thumbnailUrl,
                contentDescription = video.title,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            )
            val durLabel = if (video.durationSec > 0L) NewPipeYouTubeEngine.formatDuration(video.durationSec) else "LIVE"
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(
                        if (durLabel == "LIVE") YtColors.Red else Color.Black.copy(alpha = 0.82f),
                        RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = durLabel,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AvatarCircle(url = video.uploaderAvatarUrl, fallbackName = video.uploaderName, sizeDp = 36)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = video.title,
                    color = YtColors.TextPrimary,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildList {
                    if (video.uploaderName.isNotBlank()) add(video.uploaderName)
                    if (video.viewCount >= 0L) add("${NewPipeYouTubeEngine.formatCount(video.viewCount)} views")
                    if (video.publishedText.isNotBlank()) add(video.publishedText)
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        color = YtColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun YtActionPill(
    label: String,
    icon: ImageVector,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) YtColors.PillActive else YtColors.Pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) Color(0xFF0F0F0F) else YtColors.TextPrimary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) Color(0xFF0F0F0F) else YtColors.TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
internal fun YtCommentRow(comment: YouTubeComment) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        AvatarCircle(url = comment.avatarUrl, fallbackName = comment.author, sizeDp = 30)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (comment.isPinned) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(LucideIcons.Pin, null, tint = YtColors.TextSecondary, modifier = Modifier.size(11.dp))
                    Text("Pinned", color = YtColors.TextSecondary, fontSize = 11.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = comment.author,
                    fontSize = 12.sp,
                    fontWeight = if (comment.isChannelOwner) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (comment.isChannelOwner) Color.White else YtColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (comment.isVerified) {
                    Icon(LucideIcons.BadgeCheck, null, tint = YtColors.TextSecondary, modifier = Modifier.size(12.dp))
                }
                if (comment.publishedText.isNotBlank()) {
                    Text(comment.publishedText, fontSize = 11.sp, color = YtColors.TextSecondary)
                }
            }
            Text(
                text = comment.text,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                color = YtColors.TextPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                val likes = comment.textualLikeCount.ifBlank {
                    if (comment.likeCount > 0) NewPipeYouTubeEngine.formatCount(comment.likeCount.toLong()) else ""
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(LucideIcons.ThumbsUp, null, tint = YtColors.TextSecondary, modifier = Modifier.size(13.dp))
                    if (likes.isNotBlank()) Text(likes, fontSize = 11.5.sp, color = YtColors.TextSecondary)
                }
                if (comment.isHearted) {
                    Icon(LucideIcons.Heart, null, tint = YtColors.Red, modifier = Modifier.size(13.dp))
                }
                if (comment.replyCount > 0) {
                    Text(
                        "${comment.replyCount} replies",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = YtColors.Blue
                    )
                }
            }
        }
    }
}

/**
 * Pure YouTube Captions (CC) Sheet — Auto-translate lives right INSIDE the captions menu,
 * alongside caption tracks, optional YouTube tlang, live Vosk audio bridge, external SRT/VTT,
 * and subtitle position/style shortcut.
 */
@Composable
internal fun YtCaptionsSheetContent(
    tracks: List<ExtractedCaptionTrack>,
    selectedTrack: ExtractedCaptionTrack?,
    captionsOff: Boolean,
    settings: AppSettings,
    voskAvailable: Boolean,
    onSelectOff: () -> Unit,
    onSelectTrack: (ExtractedCaptionTrack) -> Unit,
    onSelectTranslateMode: (String) -> Unit,
    onOpenTargetPicker: () -> Unit,
    onToggleVoskBridge: () -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onOpenStyleAndPosition: () -> Unit,
    onOpenAiDub: () -> Unit = {},
    onClose: () -> Unit
) {
    val targetLangName = LanguageCatalog.findByCode(settings.targetLang).name.substringBefore(" (")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(YtColors.Surface)
            .verticalScroll(rememberScrollState())
            .padding(top = 14.dp, bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(LucideIcons.Captions, null, tint = YtColors.TextPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("Captions", color = YtColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(LucideIcons.X, null, tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = YtColors.Divider)

        // Translate option directly inside CC menu (just like YouTube Auto-translate!)
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(LucideIcons.Globe, null, tint = YtColors.Blue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Translate captions",
                    color = YtColors.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = YtColors.Pill,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenTargetPicker)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("To: $targetLangName", color = YtColors.TextPrimary, fontSize = 12.sp)
                        Icon(LucideIcons.ChevronRight, null, tint = YtColors.TextSecondary, modifier = Modifier.size(13.dp))
                    }
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "OFF" to "Off",
                    "MLKIT" to "On-device (ML Kit)",
                    "HYBRID" to "Smart Hybrid",
                    "YT_TLANG" to "YouTube tlang"
                ).forEach { (key, label) ->
                    val active = settings.ytTranslateMode == key
                    Surface(
                        color = if (active) YtColors.PillActive else YtColors.Pill,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectTranslateMode(key) }
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (active) Color(0xFF0F0F0F) else YtColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = YtColors.Divider)

        // Caption tracks list
        YtSheetRow(
            label = "Off",
            selected = captionsOff && !settings.ytVoskFallbackEnabled,
            onClick = onSelectOff
        )
        tracks.forEach { track ->
            YtSheetRow(
                label = track.displayName,
                subtitle = if (track.isOriginalSpeech) "Original spoken audio track" else null,
                selected = !captionsOff && !settings.ytVoskFallbackEnabled && selectedTrack?.id == track.id,
                onClick = { onSelectTrack(track) }
            )
        }
        if (tracks.isEmpty()) {
            Text(
                text = "No built-in caption tracks on this video.",
                color = YtColors.TextSecondary,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        HorizontalDivider(color = YtColors.Divider, modifier = Modifier.padding(vertical = 4.dp))

        // Live ExoPlayer -> Vosk PCM bridge (no screen capture / no mic!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleVoskBridge)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(LucideIcons.AudioLines, null, tint = if (settings.ytVoskFallbackEnabled) YtColors.Blue else YtColors.TextPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Live offline captions (Vosk)", color = YtColors.TextPrimary, fontSize = 13.5.sp)
                Text(
                    if (voskAvailable) "Transcribes player audio directly (no screen capture)"
                    else "Download a Vosk model in Models tab first",
                    color = YtColors.TextSecondary,
                    fontSize = 11.5.sp
                )
            }
            Switch(
                checked = settings.ytVoskFallbackEnabled,
                onCheckedChange = { onToggleVoskBridge() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF0F0F0F),
                    checkedTrackColor = YtColors.PillActive,
                    uncheckedThumbColor = YtColors.TextSecondary,
                    uncheckedTrackColor = YtColors.Pill
                )
            )
        }

        // Load external subtitle file (.SRT / .VTT)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPickExternalSubtitle)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(LucideIcons.FileText, null, tint = YtColors.TextPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text("Load subtitle file (.SRT / .VTT)", color = YtColors.TextPrimary, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
            Icon(LucideIcons.ChevronRight, null, tint = YtColors.TextSecondary, modifier = Modifier.size(15.dp))
        }

        // AI Voice Dubbing shortcut right inside CC menu so it is always easy to find
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenAiDub)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(LucideIcons.Sparkles, null, tint = if (settings.ytDubEnabled) YtColors.Blue else YtColors.TextPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("AI Voice Dubbing", color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (settings.ytDubEnabled) "Active · tap to manage voices, pre-dub & NVIDIA key"
                    else "Offline neural voices or free NVIDIA MagpieTTS",
                    color = YtColors.TextSecondary,
                    fontSize = 11.5.sp
                )
            }
            Icon(LucideIcons.ChevronRight, null, tint = YtColors.TextSecondary, modifier = Modifier.size(15.dp))
        }

        // Subtitle position & style shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenStyleAndPosition)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(LucideIcons.SlidersHorizontal, null, tint = YtColors.TextPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Subtitle position, size & style", color = YtColors.TextPrimary, fontSize = 13.5.sp)
                Text("Drag subtitles on video or fine-tune spacing, color & sync", color = YtColors.TextSecondary, fontSize = 11.5.sp)
            }
            Icon(LucideIcons.ChevronRight, null, tint = YtColors.TextSecondary, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun YtSheetRow(
    label: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) {
            if (selected) {
                Icon(LucideIcons.Check, null, tint = YtColors.TextPrimary, modifier = Modifier.size(16.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                label,
                color = YtColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = YtColors.TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
internal fun YtCommentsSheetContent(
    comments: List<YouTubeComment>,
    totalCount: Int,
    loading: Boolean,
    loadingMore: Boolean,
    disabled: Boolean,
    hasMore: Boolean,
    error: String?,
    onLoadMore: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp, max = 560.dp)
            .background(YtColors.Surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Comments", color = YtColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (totalCount > 0) {
                Spacer(Modifier.width(8.dp))
                Text(NewPipeYouTubeEngine.formatCount(totalCount.toLong()), color = YtColors.TextSecondary, fontSize = 14.sp)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.X, null, tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
        HorizontalDivider(color = YtColors.Divider)

        when {
            loading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = YtColors.TextPrimary)
            }
            disabled -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Comments are turned off for this video.", color = YtColors.TextSecondary, fontSize = 13.5.sp)
            }
            error != null && comments.isEmpty() -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(error, color = YtColors.TextSecondary, fontSize = 13.sp)
            }
            comments.isEmpty() -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("No comments yet.", color = YtColors.TextSecondary, fontSize = 13.sp)
            }
            else -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(comments, key = { idx, it -> "${idx}_${it.id}" }) { _, comment ->
                        YtCommentRow(comment)
                        HorizontalDivider(color = YtColors.Divider, thickness = 0.5.dp)
                    }
                    if (hasMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !loadingMore, onClick = onLoadMore)
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (loadingMore) {
                                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = YtColors.TextPrimary)
                                } else {
                                    Text("Load more comments", color = YtColors.Blue, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun YtDescriptionSheetContent(
    media: ExtractedMedia,
    onSeekChapter: (Long) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .background(YtColors.Surface)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Description", color = YtColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.X, null, tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
        HorizontalDivider(color = YtColors.Divider)

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(media.title, color = YtColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (media.likeCount >= 0L) MetaStat(NewPipeYouTubeEngine.formatCount(media.likeCount), "Likes")
                if (media.viewCount >= 0L) MetaStat(NewPipeYouTubeEngine.formatCount(media.viewCount), "Views")
                if (media.publishedText.isNotBlank()) MetaStat(media.publishedText, "Published")
            }
            if (media.chapters.isNotEmpty()) {
                HorizontalDivider(color = YtColors.Divider)
                Text("Chapters", color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                media.chapters.forEach { ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSeekChapter(ch.startMs) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            TranscriptExporter.formatTimecode(ch.startMs, '.').substring(3, 8),
                            color = YtColors.Blue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(ch.title, color = YtColors.TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (media.descriptionText.isNotBlank()) {
                HorizontalDivider(color = YtColors.Divider)
                Text(
                    media.descriptionText,
                    color = YtColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
private fun MetaStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = YtColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = YtColors.TextSecondary, fontSize = 11.sp)
    }
}

@Composable
internal fun YtTranscriptSheetContent(
    cues: List<SubtitleCue>,
    activeCueIdx: Int,
    translatedMap: Map<String, String>,
    targetLang: String,
    showOriginal: Boolean,
    showTranslated: Boolean,
    onSeek: (Long) -> Unit,
    onSpeak: (String, Boolean) -> Unit,
    onCopy: (String) -> Unit,
    onClose: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activeCueIdx) {
        if (activeCueIdx >= 0) runCatching { listState.animateScrollToItem((activeCueIdx - 1).coerceAtLeast(0)) }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 260.dp, max = 520.dp)
            .background(YtColors.Surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Transcript", color = YtColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text("${cues.size} lines", color = YtColors.TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.X, null, tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
        HorizontalDivider(color = YtColors.Divider)
        if (cues.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("No transcript loaded yet. Open CC to pick a track or load an SRT/VTT file.", color = YtColors.TextSecondary, fontSize = 13.sp)
            }
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(cues, key = { _, c -> c.index }) { idx, cue ->
                    val isActive = idx == activeCueIdx
                    val tr = translatedMap["$targetLang|${cue.index}"].orEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isActive) YtColors.Pill else Color.Transparent)
                            .clickable { onSeek(cue.startMs) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            TranscriptExporter.formatTimecode(cue.startMs, '.').substring(3, 8),
                            color = if (isActive) YtColors.Red else YtColors.Blue,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(42.dp).padding(top = 2.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            if (showOriginal) {
                                Text(cue.text, color = YtColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                            }
                            if (showTranslated && tr.isNotBlank()) {
                                Text(tr, color = YtColors.TextPrimary, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal)
                            }
                        }
                        Icon(
                            LucideIcons.Volume2, null, tint = YtColors.TextSecondary,
                            modifier = Modifier.size(28.dp).clickable { onSpeak(tr.ifBlank { cue.text }, tr.isNotBlank()) }.padding(6.dp)
                        )
                        Icon(
                            LucideIcons.Copy, null, tint = YtColors.TextSecondary,
                            modifier = Modifier.size(28.dp).clickable { onCopy(if (tr.isNotBlank()) "${cue.text}\n$tr" else cue.text) }.padding(6.dp)
                        )
                    }
                    HorizontalDivider(color = YtColors.Divider, thickness = 0.5.dp)
                }
            }
        }
    }
}

@Composable
internal fun YtCustomizeSheetContent(
    settings: AppSettings,
    activeTab: Int,
    onTabChange: (Int) -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    audioOnly: Boolean,
    onToggleAudioOnly: () -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onClose: () -> Unit
) {
    val tabs = listOf("Position", "Style", "Playback")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(YtColors.Surface)
            .padding(top = 14.dp, bottom = 26.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Player & subtitle settings", color = YtColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.X, null, tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(YtColors.Pill, RoundedCornerShape(8.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            tabs.forEachIndexed { i, lbl ->
                val sel = activeTab == i
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) YtColors.PillActive else Color.Transparent)
                        .clickable { onTabChange(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (sel) Color(0xFF0F0F0F) else YtColors.TextSecondary)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = YtColors.Divider)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                0 -> {
                    Text("Drag subtitles directly on the video, or double-tap them to center.", color = YtColors.TextSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Top" to -0.78f, "Upper" to -0.58f, "Mid" to -0.38f, "Lower" to -0.18f, "Bottom" to -0.05f).forEach { (l, y) ->
                            YtChoiceChip(l, abs(settings.ytSubOffsetY - y) < 0.04f, Modifier.weight(1f)) {
                                onUpdate { it.copy(ytSubOffsetY = y) }
                            }
                        }
                    }
                    YtSlider("Horizontal (X)", "${(settings.ytSubOffsetX * 100).roundToInt()}%", settings.ytSubOffsetX, -0.42f..0.42f) { v -> onUpdate { it.copy(ytSubOffsetX = v) } }
                    YtSlider("Vertical from bottom (Y)", "${(-settings.ytSubOffsetY * 100).roundToInt()}%", -settings.ytSubOffsetY, -0.02f..0.82f) { v -> onUpdate { it.copy(ytSubOffsetY = -v) } }
                    YtSlider("Max width", "${settings.ytSubWidthPct}%", settings.ytSubWidthPct.toFloat(), 45f..98f) { v -> onUpdate { it.copy(ytSubWidthPct = v.roundToInt()) } }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Align", color = YtColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        listOf("LEFT" to "Left", "CENTER" to "Center", "RIGHT" to "Right").forEach { (k, l) ->
                            YtChoiceChip(l, settings.ytSubAlign == k) { onUpdate { it.copy(ytSubAlign = k) } }
                        }
                    }
                    YtSwitchRow("Lock subtitle drag position", settings.ytSubLocked) { v -> onUpdate { it.copy(ytSubLocked = v) } }
                    YtActionPill("Reset position", LucideIcons.RotateCcw) {
                        onUpdate { it.copy(ytSubOffsetX = 0f, ytSubOffsetY = -0.08f, ytSubWidthPct = 88, ytSubAlign = "CENTER") }
                    }
                }
                1 -> {
                    val previewBg = if (settings.ytSubBgOpacity > 0.01f) Color.Black.copy(settings.ytSubBgOpacity) else Color.Transparent
                    val shadow = if (settings.ytSubShadow) Shadow(Color.Black.copy(0.9f), Offset(0f, 1.5f), 4f) else null
                    Box(
                        modifier = Modifier.fillMaxWidth().height(58.dp).background(Color(0xFF202020), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.background(previewBg, RoundedCornerShape(settings.ytSubCornerRadius.dp)).padding(horizontal = settings.ytSubPaddingH.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (settings.ytSubShowOriginal) {
                                Text("Original subtitle line", style = TextStyle(fontSize = (settings.ytSubFontSizeSp - 2f).coerceAtLeast(8f).sp, color = parseYtColor(settings.ytSubOriginalColorHex), shadow = shadow))
                            }
                            if (settings.ytSubShowTranslated) {
                                Text("Translated subtitle preview", style = TextStyle(fontSize = settings.ytSubFontSizeSp.sp, fontWeight = if (settings.ytSubBold) FontWeight.SemiBold else FontWeight.Medium, color = parseYtColor(settings.ytSubTextColorHex), shadow = shadow))
                            }
                        }
                    }
                    YtSlider("Font size", "${String.format(Locale.US, "%.1f", settings.ytSubFontSizeSp)} sp", settings.ytSubFontSizeSp, 8.5f..24f) { v -> onUpdate { it.copy(ytSubFontSizeSp = (v * 2f).roundToInt() / 2f) } }
                    YtSlider("Background opacity", "${(settings.ytSubBgOpacity * 100).roundToInt()}%", settings.ytSubBgOpacity, 0f..1f) { v -> onUpdate { it.copy(ytSubBgOpacity = v) } }
                    YtSlider("Max lines", "${settings.ytSubMaxLines}", settings.ytSubMaxLines.toFloat(), 1f..4f, steps = 2) { v -> onUpdate { it.copy(ytSubMaxLines = v.roundToInt().coerceIn(1, 4)) } }
                    YtSlider("Corner radius", "${settings.ytSubCornerRadius} dp", settings.ytSubCornerRadius.toFloat(), 0f..14f) { v -> onUpdate { it.copy(ytSubCornerRadius = v.roundToInt()) } }
                    YtSlider("Horizontal padding", "${settings.ytSubPaddingH} dp", settings.ytSubPaddingH.toFloat(), 2f..16f) { v -> onUpdate { it.copy(ytSubPaddingH = v.roundToInt()) } }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Text color", color = YtColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        YT_SUBTITLE_SWATCHES.forEach { (hex, _) ->
                            val sel = settings.ytSubTextColorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(parseYtColor(hex))
                                    .border(if (sel) 2.dp else 1.dp, if (sel) YtColors.Red else Color.White.copy(0.25f), CircleShape)
                                    .clickable { onUpdate { it.copy(ytSubTextColorHex = hex) } }
                            )
                        }
                    }
                    YtSwitchRow("Show original line", settings.ytSubShowOriginal) { v -> onUpdate { it.copy(ytSubShowOriginal = v) } }
                    YtSwitchRow("Show translated line", settings.ytSubShowTranslated) { v -> onUpdate { it.copy(ytSubShowTranslated = v) } }
                    YtSwitchRow("Bold translated text", settings.ytSubBold) { v -> onUpdate { it.copy(ytSubBold = v) } }
                    YtSwitchRow("Drop shadow", settings.ytSubShadow) { v -> onUpdate { it.copy(ytSubShadow = v) } }
                }
                2 -> {
                    YtSlider("Playback speed", "${String.format(Locale.US, "%.2f", settings.ytPlaybackSpeed)}x", settings.ytPlaybackSpeed, 0.25f..3.0f) { v ->
                        onUpdate { it.copy(ytPlaybackSpeed = ((v * 20f).roundToInt() / 20f).coerceIn(0.25f, 3.0f)) }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                            YtChoiceChip("${String.format(Locale.US, "%.2f", spd).trimEnd('0').trimEnd('.')}x", abs(settings.ytPlaybackSpeed - spd) < 0.02f) {
                                onUpdate { it.copy(ytPlaybackSpeed = spd) }
                            }
                        }
                    }
                    YtSlider("Subtitle sync offset", String.format(Locale.US, "%+.1fs", settings.ytSubSyncOffsetMs / 1000f), settings.ytSubSyncOffsetMs / 1000f, -5f..5f) { v ->
                        onUpdate { it.copy(ytSubSyncOffsetMs = ((v * 10f).roundToInt() * 100L).coerceIn(-5000L, 5000L)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(-1000L to "-1s", -500L to "-0.5s", 0L to "0s", 500L to "+0.5s", 1000L to "+1s").forEach { (d, lbl) ->
                            YtChoiceChip(lbl, d == 0L && settings.ytSubSyncOffsetMs == 0L, Modifier.weight(1f)) {
                                onUpdate { it.copy(ytSubSyncOffsetMs = if (d == 0L) 0L else (it.ytSubSyncOffsetMs + d).coerceIn(-5000L, 5000L)) }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Video fit", color = YtColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        listOf("FIT" to "Fit", "FILL" to "Stretch", "ZOOM" to "Crop").forEach { (k, l) ->
                            YtChoiceChip(l, settings.ytResizeMode == k) { onUpdate { it.copy(ytResizeMode = k) } }
                        }
                    }
                    YtSwitchRow("Audio only stream", audioOnly) { onToggleAudioOnly() }
                    YtSwitchRow("Loop video", settings.ytRepeatVideo) { v -> onUpdate { it.copy(ytRepeatVideo = v) } }
                    YtActionPill(if (isFullscreen) "Exit fullscreen" else "Fullscreen", if (isFullscreen) LucideIcons.Minimize2 else LucideIcons.Maximize2) {
                        onToggleFullscreen()
                    }
                }
            }
        }
    }
}

@Composable
private fun YtChoiceChip(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) YtColors.PillActive else YtColors.Pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 11.sp, color = if (active) Color(0xFF0F0F0F) else YtColors.TextPrimary, maxLines = 1)
    }
}

@Composable
private fun YtSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = YtColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(valueText, color = YtColors.TextSecondary, fontSize = 12.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(thumbColor = YtColors.Red, activeTrackColor = YtColors.Red, inactiveTrackColor = YtColors.Pill),
            modifier = Modifier.height(26.dp)
        )
    }
}

@Composable
private fun YtSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = YtColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0F0F0F),
                checkedTrackColor = YtColors.PillActive,
                uncheckedThumbColor = YtColors.TextSecondary,
                uncheckedTrackColor = YtColors.Pill
            )
        )
    }
}
