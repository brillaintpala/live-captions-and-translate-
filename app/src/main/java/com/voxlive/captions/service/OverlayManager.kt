package com.voxlive.captions.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.CaptureStatus
import com.voxlive.captions.data.model.RuntimeState
import kotlin.math.abs

class OverlayManager(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onSwapLanguages: () -> Unit,
    private val onFontDelta: (Float) -> Unit,
    private val onClose: () -> Unit,
    private val onOpenApp: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var headerBar: LinearLayout? = null
    private var expandedContent: LinearLayout? = null
    private var originalTextView: TextView? = null
    private var translatedTextView: TextView? = null
    private var statusBadge: TextView? = null
    private var pauseBtn: TextView? = null
    private var collapseBtn: TextView? = null
    private var isCollapsed = false
    private var controlsVisible = true
    private var lastCinemaMode = true
    private var lastBottomAnchor = true

    private val autoHideControlsRunnable = Runnable {
        if (lastCinemaMode && !isCollapsed) {
            controlsVisible = false
            headerBar?.visibility = View.GONE
        }
    }

    val isShowing: Boolean
        get() = rootView != null

    fun canDrawOverlays(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    @SuppressLint("ClickableViewAccessibility")
    fun show(settings: AppSettings, state: RuntimeState): Boolean {
        if (!canDrawOverlays()) return false
        if (rootView != null) {
            update(settings, state)
            return true
        }

        lastCinemaMode = settings.overlayCinemaMode
        lastBottomAnchor = settings.overlayBottomAnchor
        controlsVisible = true

        val dm = context.resources.displayMetrics
        val widthPx = computeWidthPx(dm.widthPixels, dm.heightPixels, settings.overlayWidthPercent)

        val params = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            buildFlags(settings.overlayLocked),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (settings.overlayBottomAnchor) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
            y = if (settings.overlayBottomAnchor) dp(72) else dp(88)
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(10))
            background = makeBackground(settings.overlayOpacity, settings.overlayCinemaMode)
            elevation = dp(10).toFloat()
        }

        // Compact header / drag bar (auto-hides in Cinema Mode when watching YouTube)
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }
        headerBar = header

        val badge = TextView(context).apply {
            text = "● LIVE  ${settings.sourceLang.uppercase()}→${settings.targetLang.uppercase()}"
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onOpenApp() }
        }
        statusBadge = badge

        val smallerBtn = makeActionChip("A−") {
            onFontDelta(-2f)
            bumpControlsTimeout()
        }
        val largerBtn = makeActionChip("A+") {
            onFontDelta(2f)
            bumpControlsTimeout()
        }
        val swapBtn = makeActionChip("⇄") {
            onSwapLanguages()
            bumpControlsTimeout()
        }
        val pBtn = makeActionChip("❚❚") {
            onTogglePause()
            bumpControlsTimeout()
        }.also { pauseBtn = it }
        val cBtn = makeActionChip("−") {
            isCollapsed = !isCollapsed
            expandedContent?.visibility = if (isCollapsed) View.GONE else View.VISIBLE
            collapseBtn?.text = if (isCollapsed) "+" else "−"
            if (isCollapsed) {
                handler.removeCallbacks(autoHideControlsRunnable)
                controlsVisible = true
                headerBar?.visibility = View.VISIBLE
            } else {
                bumpControlsTimeout()
            }
        }.also { collapseBtn = it }
        val closeBtn = makeActionChip("✕") { onClose() }

        header.addView(badge)
        header.addView(smallerBtn)
        header.addView(largerBtn)
        header.addView(swapBtn)
        header.addView(pBtn)
        header.addView(cBtn)
        header.addView(closeBtn)

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val origView = TextView(context).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, (settings.overlayFontSizeSp - 3f).coerceAtLeast(11f))
            maxLines = 2
            gravity = Gravity.CENTER_HORIZONTAL
            ellipsize = TextUtils.TruncateAt.START
            setShadowLayer(4f, 0f, 1.5f, Color.BLACK)
            setPadding(0, 0, 0, dp(2))
        }
        originalTextView = origView

        val transView = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.overlayFontSizeSp.coerceIn(12f, 34f))
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 3
            gravity = Gravity.CENTER_HORIZONTAL
            ellipsize = TextUtils.TruncateAt.START
            setShadowLayer(5f, 0f, 2f, Color.BLACK)
            setLineSpacing(dp(2).toFloat(), 1.08f)
            text = "Play your video — subtitles appear here"
        }
        translatedTextView = transView

        content.addView(origView)
        content.addView(transView)
        expandedContent = content

        container.addView(header)
        container.addView(content)

        // Smooth drag-to-reposition anywhere (supports both TOP & BOTTOM anchor) + tap to toggle cinema controls
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false
        container.setOnTouchListener { _, event ->
            val lp = layoutParams ?: return@setOnTouchListener false
            if (settings.overlayLocked) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) dragging = true
                    lp.x = initialX + dx
                    lp.y = if (lastBottomAnchor) {
                        (initialY - dy).coerceAtLeast(0)
                    } else {
                        (initialY + dy).coerceAtLeast(0)
                    }
                    runCatching { windowManager.updateViewLayout(container, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging && lastCinemaMode && !isCollapsed) {
                        controlsVisible = !controlsVisible
                        headerBar?.visibility = if (controlsVisible) View.VISIBLE else View.GONE
                        if (controlsVisible) bumpControlsTimeout()
                    }
                    true
                }
                else -> false
            }
        }

        return try {
            windowManager.addView(container, params)
            rootView = container
            layoutParams = params
            update(settings, state)
            if (settings.overlayCinemaMode) bumpControlsTimeout()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Re-computes optimal width when rotating between portrait and fullscreen landscape YouTube. */
    fun refreshLayoutForOrientation(settings: AppSettings) {
        val view = rootView ?: return
        val lp = layoutParams ?: return
        val dm = context.resources.displayMetrics
        lp.width = computeWidthPx(dm.widthPixels, dm.heightPixels, settings.overlayWidthPercent)
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    fun update(settings: AppSettings, state: RuntimeState) {
        val view = rootView ?: return
        val lp = layoutParams ?: return

        val dm = context.resources.displayMetrics
        val targetWidth = computeWidthPx(dm.widthPixels, dm.heightPixels, settings.overlayWidthPercent)
        val desiredFlags = buildFlags(settings.overlayLocked)
        val desiredGravity = (if (settings.overlayBottomAnchor) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
        val anchorChanged = lastBottomAnchor != settings.overlayBottomAnchor
        lastBottomAnchor = settings.overlayBottomAnchor
        lastCinemaMode = settings.overlayCinemaMode

        if (lp.width != targetWidth || lp.flags != desiredFlags || lp.gravity != desiredGravity) {
            lp.width = targetWidth
            lp.flags = desiredFlags
            lp.gravity = desiredGravity
            if (anchorChanged) {
                lp.y = if (settings.overlayBottomAnchor) dp(72) else dp(88)
            }
            runCatching { windowManager.updateViewLayout(view, lp) }
        }

        if (!settings.overlayCinemaMode) {
            handler.removeCallbacks(autoHideControlsRunnable)
            controlsVisible = true
            headerBar?.visibility = View.VISIBLE
        }

        view.background = makeBackground(settings.overlayOpacity, settings.overlayCinemaMode && !controlsVisible)

        val liveOrig = state.partialOriginal.ifBlank {
            state.segments.lastOrNull()?.originalText.orEmpty()
        }
        val liveTrans = state.partialTranslated.ifBlank {
            state.segments.lastOrNull()?.translatedText.orEmpty()
        }

        val isListening = state.status == CaptureStatus.LISTENING || state.status == CaptureStatus.STARTING
        val statusDot = if (isListening) "● LIVE" else "◐ PAUSED"
        val latencyText = if (state.lastLatencyMs > 0L) " ${state.lastLatencyMs}ms" else ""
        statusBadge?.text = "$statusDot ${settings.sourceLang.uppercase()}→${settings.targetLang.uppercase()}$latencyText"
        statusBadge?.setTextColor(
            Color.parseColor(if (isListening) "#00E5FF" else "#F59E0B")
        )
        pauseBtn?.text = if (isListening) "❚❚" else "▶"

        originalTextView?.apply {
            visibility = if (settings.overlayShowOriginal && liveOrig.isNotBlank()) View.VISIBLE else View.GONE
            text = liveOrig
            setTextSize(TypedValue.COMPLEX_UNIT_SP, (settings.overlayFontSizeSp - 3f).coerceAtLeast(11f))
        }

        translatedTextView?.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.overlayFontSizeSp.coerceIn(12f, 34f))
            text = when {
                liveTrans.isNotBlank() -> liveTrans
                liveOrig.isNotBlank() -> liveOrig
                state.status == CaptureStatus.PAUSED -> "Paused — tap here for controls"
                else -> "Play your video — subtitles appear here"
            }
        }
    }

    fun hide() {
        handler.removeCallbacks(autoHideControlsRunnable)
        rootView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        rootView = null
        layoutParams = null
        headerBar = null
        expandedContent = null
        originalTextView = null
        translatedTextView = null
        statusBadge = null
        pauseBtn = null
        collapseBtn = null
    }

    private fun bumpControlsTimeout() {
        handler.removeCallbacks(autoHideControlsRunnable)
        if (lastCinemaMode && !isCollapsed) {
            handler.postDelayed(autoHideControlsRunnable, 4200L)
        }
    }

    private fun computeWidthPx(widthPx: Int, heightPx: Int, widthPercent: Int): Int {
        val isLandscape = widthPx > heightPx
        // In fullscreen landscape YouTube, cap width to ~78% for classic cinema subtitles
        val effectivePct = if (isLandscape) widthPercent.coerceIn(55, 82) else widthPercent.coerceIn(60, 100)
        return (widthPx * effectivePct) / 100
    }

    private fun buildFlags(locked: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (locked) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun makeBackground(opacity: Float, minimalCinema: Boolean): GradientDrawable {
        val baseAlpha = if (minimalCinema) (opacity * 0.78f).coerceIn(0.35f, 0.9f) else opacity.coerceIn(0.35f, 1.0f)
        val alpha = (baseAlpha * 255).toInt()
        return GradientDrawable().apply {
            setColor(Color.argb(alpha, 5, 8, 15))
            cornerRadius = dp(if (minimalCinema) 12 else 16).toFloat()
            if (!minimalCinema) {
                setStroke(dp(1), Color.argb(105, 0, 229, 255))
            }
        }
    }

    private fun makeActionChip(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            val p = LinearLayout.LayoutParams(dp(26), dp(22)).apply {
                marginStart = dp(4)
            }
            layoutParams = p
            background = GradientDrawable().apply {
                setColor(Color.argb(95, 30, 41, 59))
                cornerRadius = dp(7).toFloat()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
}
