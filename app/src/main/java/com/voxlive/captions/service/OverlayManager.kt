package com.voxlive.captions.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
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
    private val onClose: () -> Unit,
    private val onOpenApp: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var expandedContent: LinearLayout? = null
    private var originalTextView: TextView? = null
    private var translatedTextView: TextView? = null
    private var statusBadge: TextView? = null
    private var pauseBtn: TextView? = null
    private var collapseBtn: TextView? = null
    private var isCollapsed = false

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

        val dm = context.resources.displayMetrics
        val widthPx = ((dm.widthPixels * settings.overlayWidthPercent.coerceIn(55, 100)) / 100)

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
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(96)
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(10))
            background = makeBackground(settings.overlayOpacity)
            elevation = dp(10).toFloat()
        }

        // Header / drag bar
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }

        val badge = TextView(context).apply {
            text = "● LIVE  ${settings.sourceLang.uppercase()}→${settings.targetLang.uppercase()}"
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onOpenApp() }
        }
        statusBadge = badge

        val swapBtn = makeActionChip("⇄") { onSwapLanguages() }
        val pBtn = makeActionChip("❚❚") { onTogglePause() }.also { pauseBtn = it }
        val cBtn = makeActionChip("−") {
            isCollapsed = !isCollapsed
            expandedContent?.visibility = if (isCollapsed) View.GONE else View.VISIBLE
            collapseBtn?.text = if (isCollapsed) "+" else "−"
        }.also { collapseBtn = it }
        val closeBtn = makeActionChip("✕") { onClose() }

        header.addView(badge)
        header.addView(swapBtn)
        header.addView(pBtn)
        header.addView(cBtn)
        header.addView(closeBtn)

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val origView = TextView(context).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, (settings.overlayFontSizeSp - 2f).coerceAtLeast(11f))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.START
            setPadding(0, dp(2), 0, dp(2))
        }
        originalTextView = origView

        val transView = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.overlayFontSizeSp.coerceIn(12f, 34f))
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.START
            setLineSpacing(dp(2).toFloat(), 1.05f)
            text = "Listening for speech…"
        }
        translatedTextView = transView

        content.addView(origView)
        content.addView(transView)
        expandedContent = content

        container.addView(header)
        container.addView(content)

        // Smooth drag-to-reposition anywhere on screen
        var initialY = 0
        var initialX = 0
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
                    if (abs(dx) > 6 || abs(dy) > 6) dragging = true
                    lp.x = initialX + dx
                    lp.y = (initialY + dy).coerceAtLeast(0)
                    runCatching { windowManager.updateViewLayout(container, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> dragging
                else -> false
            }
        }

        return try {
            windowManager.addView(container, params)
            rootView = container
            layoutParams = params
            update(settings, state)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun update(settings: AppSettings, state: RuntimeState) {
        val view = rootView ?: return
        val lp = layoutParams ?: return

        val dm = context.resources.displayMetrics
        val targetWidth = ((dm.widthPixels * settings.overlayWidthPercent.coerceIn(55, 100)) / 100)
        val desiredFlags = buildFlags(settings.overlayLocked)
        if (lp.width != targetWidth || lp.flags != desiredFlags) {
            lp.width = targetWidth
            lp.flags = desiredFlags
            runCatching { windowManager.updateViewLayout(view, lp) }
        }

        view.background = makeBackground(settings.overlayOpacity)

        val liveOrig = state.partialOriginal.ifBlank {
            state.segments.lastOrNull()?.originalText.orEmpty()
        }
        val liveTrans = state.partialTranslated.ifBlank {
            state.segments.lastOrNull()?.translatedText.orEmpty()
        }

        val isListening = state.status == CaptureStatus.LISTENING || state.status == CaptureStatus.STARTING
        val statusDot = if (isListening) "● LIVE" else "◐ PAUSED"
        val latencyText = if (state.lastLatencyMs > 0L) " ${state.lastLatencyMs}ms" else ""
        statusBadge?.text = "$statusDot  ${settings.sourceLang.uppercase()}→${settings.targetLang.uppercase()}$latencyText"
        statusBadge?.setTextColor(
            Color.parseColor(if (isListening) "#00E5FF" else "#F59E0B")
        )
        pauseBtn?.text = if (isListening) "❚❚" else "▶"

        originalTextView?.apply {
            visibility = if (settings.overlayShowOriginal && liveOrig.isNotBlank()) View.VISIBLE else View.GONE
            text = liveOrig
            setTextSize(TypedValue.COMPLEX_UNIT_SP, (settings.overlayFontSizeSp - 2f).coerceAtLeast(11f))
        }

        translatedTextView?.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.overlayFontSizeSp.coerceIn(12f, 34f))
            text = when {
                liveTrans.isNotBlank() -> liveTrans
                liveOrig.isNotBlank() -> liveOrig
                state.status == CaptureStatus.PAUSED -> "Paused — tap ▶ to resume"
                else -> "Listening for speech…"
            }
        }
    }

    fun hide() {
        rootView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        rootView = null
        layoutParams = null
        expandedContent = null
        originalTextView = null
        translatedTextView = null
        statusBadge = null
        pauseBtn = null
        collapseBtn = null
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

    private fun makeBackground(opacity: Float): GradientDrawable {
        val alpha = (opacity.coerceIn(0.25f, 1.0f) * 255).toInt()
        return GradientDrawable().apply {
            setColor(Color.argb(alpha, 9, 13, 22))
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), Color.argb(110, 0, 229, 255))
        }
    }

    private fun makeActionChip(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            val p = LinearLayout.LayoutParams(dp(28), dp(24)).apply {
                marginStart = dp(4)
            }
            layoutParams = p
            background = GradientDrawable().apply {
                setColor(Color.argb(85, 30, 41, 59))
                cornerRadius = dp(8).toFloat()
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
