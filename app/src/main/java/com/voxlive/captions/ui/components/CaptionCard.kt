package com.voxlive.captions.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.DisplayMode
import com.voxlive.captions.engine.text.TextProcessor
import com.voxlive.captions.ui.theme.VoxColors

@Composable
fun CaptionCard(
    segment: CaptionSegment,
    settings: AppSettings,
    onToggleStar: () -> Unit,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val speakerColors = listOf(
        VoxColors.Cyan,
        VoxColors.Emerald,
        VoxColors.Amber,
        VoxColors.Violet
    )
    val accent = speakerColors[segment.speakerIndex.coerceIn(0, speakerColors.lastIndex)]
    val cardAlpha = settings.captionBgOpacity.coerceIn(0.4f, 1.0f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = cardAlpha),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (segment.isStarred) 1.5.dp else 1.dp,
            color = if (segment.isStarred) VoxColors.Amber.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 6.dp)) {
            // Metadata strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (settings.showTimestamps) {
                    Text(
                        text = TextProcessor.formatClock(segment.timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (settings.showSpeakerLabels) {
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = segment.speaker,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (settings.showSoundTags && segment.soundTag.isNotBlank() && segment.soundTag != "Speech") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "[${segment.soundTag}]",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (settings.showLatencyBadge) {
                    LatencyBadge(
                        latencyMs = segment.latencyMs,
                        engine = segment.translationEngine
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val showOrig = settings.displayMode != DisplayMode.TRANSLATED_ONLY
            val showTrans = settings.displayMode != DisplayMode.ORIGINAL_ONLY &&
                segment.translatedText.isNotBlank()

            val fontWeight = if (settings.captionBold) FontWeight.SemiBold else FontWeight.Normal

            if (showOrig) {
                Text(
                    text = segment.originalText,
                    fontSize = if (showTrans) (settings.captionFontSizeSp - 4f).coerceAtLeast(12f).sp
                    else settings.captionFontSizeSp.sp,
                    lineHeight = if (showTrans) (settings.captionFontSizeSp - 0f).coerceAtLeast(16f).sp
                    else (settings.captionFontSizeSp + 6f).sp,
                    fontWeight = if (showTrans) FontWeight.Normal else fontWeight,
                    color = if (showTrans) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }

            if (showOrig && showTrans) {
                Spacer(modifier = Modifier.height(4.dp))
            }

            if (showTrans) {
                Text(
                    text = segment.translatedText,
                    fontSize = settings.captionFontSizeSp.sp,
                    lineHeight = (settings.captionFontSizeSp + 6f).sp,
                    fontWeight = fontWeight,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }

            // Action strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onSpeak, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "Speak aloud",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(onClick = onToggleStar, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (segment.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "Bookmark",
                        tint = if (segment.isStarred) VoxColors.Amber
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
