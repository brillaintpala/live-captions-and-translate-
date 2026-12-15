package com.voxlive.captions.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Authentic 24x24 geometric stroke icons from Lucide (https://github.com/lucide-icons/lucide).
 * Replaces `material-icons-extended` to reduce APK size and match the crisp Lucide aesthetic.
 *
 * ISC License
 * Copyright (c) 2026 Lucide Icons and Contributors
 * Permission to use, copy, modify, and/or distribute this software for any purpose with or
 * without fee is hereby granted, provided that the above copyright notice and this permission
 * notice appear in all copies.
 */
object LucideIcons {

    private fun lucideIcon(name: String, strokeWidth: Float = 1.85f, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        val stroke = SolidColor(Color.Black)
        for (d in paths) {
            builder.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = stroke,
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    val AlignCenter: ImageVector by lazy {
        lucideIcon("AlignCenter", 1.85f,
            "M21 5H3",
            "M17 12H7",
            "M19 19H5"
        )
    }

    val AlignVerticalJustifyCenter: ImageVector by lazy {
        lucideIcon("AlignVerticalJustifyCenter", 1.85f,
            "M7 16h10a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2Z",
            "M9 2h6a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2Z",
            "M2 12h20"
        )
    }

    val AlignVerticalJustifyEnd: ImageVector by lazy {
        lucideIcon("AlignVerticalJustifyEnd", 1.85f,
            "M7 12h10a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2Z",
            "M9 2h6a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2Z",
            "M2 22h20"
        )
    }

    val AlignVerticalJustifyStart: ImageVector by lazy {
        lucideIcon("AlignVerticalJustifyStart", 1.85f,
            "M7 16h10a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2Z",
            "M9 6h6a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2Z",
            "M2 2h20"
        )
    }

    val ArrowLeft: ImageVector by lazy {
        lucideIcon("ArrowLeft", 1.85f,
            "m12 19-7-7 7-7",
            "M19 12H5"
        )
    }

    val ArrowLeftRight: ImageVector by lazy {
        lucideIcon("ArrowLeftRight", 1.85f,
            "M8 3 4 7l4 4",
            "M4 7h16",
            "m16 21 4-4-4-4",
            "M20 17H4"
        )
    }

    val AudioLines: ImageVector by lazy {
        lucideIcon("AudioLines", 1.85f,
            "M2 10v3",
            "M6 6v11",
            "M10 3v18",
            "M14 8v7",
            "M18 5v13",
            "M22 10v3"
        )
    }

    val Captions: ImageVector by lazy {
        lucideIcon("Captions", 1.85f,
            "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2Z",
            "M7 15h4m4 0h2M7 11h2m4 0h4"
        )
    }

    val Check: ImageVector by lazy {
        lucideIcon("Check", 1.85f,
            "M20 6 9 17l-5-5"
        )
    }

    val CheckCircle: ImageVector by lazy {
        lucideIcon("CheckCircle", 1.85f,
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "m16 9-5.5 5.5L8 12"
        )
    }

    val ChevronDown: ImageVector by lazy {
        lucideIcon("ChevronDown", 1.85f,
            "m6 9 6 6 6-6"
        )
    }

    val ChevronRight: ImageVector by lazy {
        lucideIcon("ChevronRight", 1.85f,
            "m9 18 6-6-6-6"
        )
    }

    val Circle: ImageVector by lazy {
        lucideIcon("Circle", 1.85f,
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0"
        )
    }

    val CirclePlay: ImageVector by lazy {
        lucideIcon("CirclePlay", 1.85f,
            "M9 9.003a1 1 0 0 1 1.517-.859l4.997 2.997a1 1 0 0 1 0 1.718l-4.997 2.997A1 1 0 0 1 9 14.996z",
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0"
        )
    }

    val ClipboardPaste: ImageVector by lazy {
        lucideIcon("ClipboardPaste", 1.85f,
            "M12 14h8",
            "M16 4h2a2 2 0 0 1 2 2v2.37",
            "m17 17 3-3-3-3",
            "M8 4H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-.37",
            "M9 2h6a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-6a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1Z"
        )
    }

    val Clock: ImageVector by lazy {
        lucideIcon("Clock", 1.85f,
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "M12 6v6l4 2"
        )
    }

    val CloudDownload: ImageVector by lazy {
        lucideIcon("CloudDownload", 1.85f,
            "M12 21v-8",
            "M5 16.748A7 7 0 1 1 15.71 9h1.79a4.5 4.5 0 0 1 1.5 8.742",
            "m9 18 3 3 3-3"
        )
    }

    val Copy: ImageVector by lazy {
        lucideIcon("Copy", 1.85f,
            "M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2Z",
            "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"
        )
    }

    val Download: ImageVector by lazy {
        lucideIcon("Download", 1.85f,
            "M12 15V3",
            "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
            "m7 10 5 5 5-5"
        )
    }

    val Eraser: ImageVector by lazy {
        lucideIcon("Eraser", 1.85f,
            "M21 21H8a2 2 0 0 1-1.42-.587l-3.994-3.999a2 2 0 0 1 0-2.828l10-10a2 2 0 0 1 2.829 0l5.999 6a2 2 0 0 1 0 2.828L12.834 21",
            "m5.082 11.09 8.828 8.828"
        )
    }

    val ExternalLink: ImageVector by lazy {
        lucideIcon("ExternalLink", 1.85f,
            "M15 3h6v6",
            "M10 14 21 3",
            "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"
        )
    }

    val Eye: ImageVector by lazy {
        lucideIcon("Eye", 1.85f,
            "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0",
            "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0"
        )
    }

    val EyeOff: ImageVector by lazy {
        lucideIcon("EyeOff", 1.85f,
            "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.8 10.8 0 0 1-1.444 2.49",
            "M14.084 14.158a3 3 0 0 1-4.242-4.242",
            "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
            "m2 2 20 20"
        )
    }

    val Gauge: ImageVector by lazy {
        lucideIcon("Gauge", 1.85f,
            "m12 14 4-4",
            "M3.34 19a10 10 0 1 1 17.32 0"
        )
    }

    val Globe: ImageVector by lazy {
        lucideIcon("Globe", 1.85f,
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20",
            "M2 12h20"
        )
    }

    val Headphones: ImageVector by lazy {
        lucideIcon("Headphones", 1.85f,
            "M3 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a9 9 0 0 1 18 0v7a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3"
        )
    }

    val Keyboard: ImageVector by lazy {
        lucideIcon("Keyboard", 1.85f,
            "M10 8h.01",
            "M12 12h.01",
            "M14 8h.01",
            "M16 12h.01",
            "M18 8h.01",
            "M6 8h.01",
            "M7 16h10",
            "M8 12h.01",
            "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2Z"
        )
    }

    val Layers: ImageVector by lazy {
        lucideIcon("Layers", 1.85f,
            "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83z",
            "M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12",
            "M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17"
        )
    }

    val Link: ImageVector by lazy {
        lucideIcon("Link", 1.85f,
            "m11 6 1.5-1.5a5 5 0 0 1 8.415 3.51A5 5 0 0 1 19.5 11.5L18 13",
            "m13 18-1.5 1.5a5 5 0 0 1-8.415-3.51A5 5 0 0 1 4.5 12.5L6 11",
            "m9 15 6-6"
        )
    }

    val Lock: ImageVector by lazy {
        lucideIcon("Lock", 1.85f,
            "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2Z",
            "M7 11V7a5 5 0 0 1 10 0v4"
        )
    }

    val LockOpen: ImageVector by lazy {
        lucideIcon("LockOpen", 1.85f,
            "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2Z",
            "M7 11V7a5 5 0 0 1 9.9-1"
        )
    }

    val Maximize2: ImageVector by lazy {
        lucideIcon("Maximize2", 1.85f,
            "M15 3h6v6",
            "m21 3-7 7",
            "m3 21 7-7",
            "M9 21H3v-6"
        )
    }

    val MessageSquare: ImageVector by lazy {
        lucideIcon("MessageSquare", 1.85f,
            "M22 17a2 2 0 0 1-2 2H6.828a2 2 0 0 0-1.414.586l-2.202 2.202A.71.71 0 0 1 2 21.286V5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2z"
        )
    }

    val Mic: ImageVector by lazy {
        lucideIcon("Mic", 1.85f,
            "M12 19v3",
            "M19 10v2a7 7 0 0 1-14 0v-2",
            "M12 2h0a3 3 0 0 1 3 3v7a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-7a3 3 0 0 1 3 -3Z"
        )
    }

    val MicOff: ImageVector by lazy {
        lucideIcon("MicOff", 1.85f,
            "M12 19v3",
            "M15 9.34V5a3 3 0 0 0-5.68-1.33",
            "M16.95 16.95A7 7 0 0 1 5 12v-2",
            "M18.89 13.23A7 7 0 0 0 19 12v-2",
            "m2 2 20 20",
            "M9 9v3a3 3 0 0 0 5.12 2.12"
        )
    }

    val Minimize2: ImageVector by lazy {
        lucideIcon("Minimize2", 1.85f,
            "m14 10 7-7",
            "M20 10h-6V4",
            "m3 21 7-7",
            "M4 14h6v6"
        )
    }

    val Minus: ImageVector by lazy {
        lucideIcon("Minus", 1.85f,
            "M5 12h14"
        )
    }

    val Moon: ImageVector by lazy {
        lucideIcon("Moon", 1.85f,
            "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401"
        )
    }

    val Move: ImageVector by lazy {
        lucideIcon("Move", 1.85f,
            "M12 2v20",
            "m15 19-3 3-3-3",
            "m19 9 3 3-3 3",
            "M2 12h20",
            "m5 9-3 3 3 3",
            "m9 5 3-3 3 3"
        )
    }

    val Palette: ImageVector by lazy {
        lucideIcon("Palette", 1.85f,
            "M12 22a1 1 0 0 1 0-20 10 9 0 0 1 10 9 5 5 0 0 1-5 5h-2.25a1.75 1.75 0 0 0-1.4 2.8l.3.4a1.75 1.75 0 0 1-1.4 2.8z",
            "M13 6.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0",
            "M17 10.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0",
            "M6 12.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0",
            "M8 7.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0"
        )
    }

    val Pause: ImageVector by lazy {
        lucideIcon("Pause", 1.85f,
            "M15 3h3a1 1 0 0 1 1 1v16a1 1 0 0 1 -1 1h-3a1 1 0 0 1 -1 -1v-16a1 1 0 0 1 1 -1Z",
            "M6 3h3a1 1 0 0 1 1 1v16a1 1 0 0 1 -1 1h-3a1 1 0 0 1 -1 -1v-16a1 1 0 0 1 1 -1Z"
        )
    }

    val Pencil: ImageVector by lazy {
        lucideIcon("Pencil", 1.85f,
            "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
            "m15 5 4 4"
        )
    }

    val PictureInPicture2: ImageVector by lazy {
        lucideIcon("PictureInPicture2", 1.85f,
            "M21 9V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v10c0 1.1.9 2 2 2h4",
            "M14 13h6a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2Z"
        )
    }

    val Play: ImageVector by lazy {
        lucideIcon("Play", 1.85f,
            "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z"
        )
    }

    val Plus: ImageVector by lazy {
        lucideIcon("Plus", 1.85f,
            "M5 12h14",
            "M12 5v14"
        )
    }

    val RefreshCw: ImageVector by lazy {
        lucideIcon("RefreshCw", 1.85f,
            "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5",
            "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5"
        )
    }

    val Repeat: ImageVector by lazy {
        lucideIcon("Repeat", 1.85f,
            "m17 2 4 4-4 4",
            "M3 11v-1a4 4 0 0 1 4-4h14",
            "m7 22-4-4 4-4",
            "M21 13v1a4 4 0 0 1-4 4H3"
        )
    }

    val RotateCcw: ImageVector by lazy {
        lucideIcon("RotateCcw", 1.85f,
            "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
            "M3 3v5h5"
        )
    }

    val Save: ImageVector by lazy {
        lucideIcon("Save", 1.85f,
            "M15.2 3a2 2 0 0 1 1.4.6l3.8 3.8a2 2 0 0 1 .6 1.4V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M17 21v-7a1 1 0 0 0-1-1H8a1 1 0 0 0-1 1v7",
            "M7 3v4a1 1 0 0 0 1 1h7"
        )
    }

    val Search: ImageVector by lazy {
        lucideIcon("Search", 1.85f,
            "m21 21-4.34-4.34",
            "M3 11a8 8 0 1 0 16 0a8 8 0 1 0 -16 0"
        )
    }

    val Send: ImageVector by lazy {
        lucideIcon("Send", 1.85f,
            "M10.03 15.76a3 3 0 0 0-1.8-1.8l-5.71-2.08a1 1 0 0 1 .1-1.8l17-7a1 1 0 0 1 1.3 1.3l-7 17a1 1 0 0 1-1.86-.04z",
            "M20.7 3.3 9.34 14.66"
        )
    }

    val Share2: ImageVector by lazy {
        lucideIcon("Share2", 1.85f,
            "M15 5a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M3 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M15 19a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M8.59 13.51L15.42 17.49",
            "M15.41 6.51L8.59 10.49"
        )
    }

    val SlidersHorizontal: ImageVector by lazy {
        lucideIcon("SlidersHorizontal", 1.85f,
            "M10 5H3",
            "M12 19H3",
            "M14 3v4",
            "M16 17v4",
            "M21 12h-9",
            "M21 19h-5",
            "M21 5h-7",
            "M8 10v4",
            "M8 12H3"
        )
    }

    val Smartphone: ImageVector by lazy {
        lucideIcon("Smartphone", 1.85f,
            "M8 2h8a2 2 0 0 1 2 2v16a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-16a2 2 0 0 1 2 -2Z",
            "M12 18h.01"
        )
    }

    val Square: ImageVector by lazy {
        lucideIcon("Square", 1.85f,
            "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2Z"
        )
    }

    val Star: ImageVector by lazy {
        lucideIcon("Star", 1.85f,
            "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.12 2.12 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.12 2.12 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.12 2.12 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.12 2.12 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.12 2.12 0 0 0 1.597-1.16z"
        )
    }

    val Sun: ImageVector by lazy {
        lucideIcon("Sun", 1.85f,
            "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M12 2v2",
            "M12 20v2",
            "m4.93 4.93 1.41 1.41",
            "m17.66 17.66 1.41 1.41",
            "M2 12h2",
            "M20 12h2",
            "m6.34 17.66-1.41 1.41",
            "m19.07 4.93-1.41 1.41"
        )
    }

    val Trash2: ImageVector by lazy {
        lucideIcon("Trash2", 1.85f,
            "M10 11v6",
            "M14 11v6",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M3 6h18",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"
        )
    }

    val Tv: ImageVector by lazy {
        lucideIcon("Tv", 1.85f,
            "m17 2-5 5-5-5",
            "M4 7h16a2 2 0 0 1 2 2v11a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-11a2 2 0 0 1 2 -2Z"
        )
    }

    val Type: ImageVector by lazy {
        lucideIcon("Type", 1.85f,
            "M12 4v16",
            "M4 7V5a1 1 0 0 1 1-1h14a1 1 0 0 1 1 1v2",
            "M9 20h6"
        )
    }

    val User: ImageVector by lazy {
        lucideIcon("User", 1.85f,
            "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
            "M8 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0"
        )
    }

    val Volume2: ImageVector by lazy {
        lucideIcon("Volume2", 1.85f,
            "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
            "M16 9a5 5 0 0 1 0 6",
            "M19.364 18.364a9 9 0 0 0 0-12.728"
        )
    }

    val VolumeX: ImageVector by lazy {
        lucideIcon("VolumeX", 1.85f,
            "M11 4.702a.7.7 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.7.7 0 0 0 11 19.298z",
            "m16.5 14.5 5-5",
            "m16.5 9.5 5 5"
        )
    }

    val X: ImageVector by lazy {
        lucideIcon("X", 1.85f,
            "M18 6 6 18",
            "m6 6 12 12"
        )
    }

    val Zap: ImageVector by lazy {
        lucideIcon("Zap", 1.85f,
            "M15.914 4a1.5 1.5 0 0 0-2.474-1.561l-9 9A1.5 1.5 0 0 0 5.5 14h4.002a.5.5 0 0 1 .471.666L8.086 20a1.5 1.5 0 0 0 2.475 1.56l9-9A1.5 1.5 0 0 0 18.5 10h-3.997a.5.5 0 0 1-.472-.667z"
        )
    }

}
