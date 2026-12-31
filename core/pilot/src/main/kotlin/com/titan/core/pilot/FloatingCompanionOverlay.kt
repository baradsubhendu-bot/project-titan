package com.titan.core.pilot

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class OrbVisualState { IDLE, LISTENING, THINKING, ACTING, GUIDE, STOPPED }

/**
 * Freefall-style always-on Floating Companion Orb + Animated Flying Cursor + Tap Ripple + Speech Bubble.
 * Rendered via `TYPE_ACCESSIBILITY_OVERLAY` (API 22+, NO extra overlay permission needed once Pilot is ON).
 * Pure Canvas + ValueAnimator — lightweight and smooth on low-RAM Android 10 phones (e.g. vivo 1929).
 */
class FloatingCompanionOverlay(
    private val context: Context,
    private val onQuickNav: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val wm: WindowManager? get() = context.getSystemService(WindowManager::class.java)
    private val d: Float get() = context.resources.displayMetrics.density
    private fun px(v: Int): Int = (v * d).toInt()

    private var orbView: FloatingOrbView? = null
    private var orbParams: WindowManager.LayoutParams? = null
    private var menuView: LinearLayout? = null
    private var cursorView: CompanionCursorView? = null
    private var menuExpanded = false
    private var lastTapAt = 0L

    @Volatile private var orbEnabled = true
    @Volatile private var visualState = OrbVisualState.IDLE
    @Volatile private var currentMode = PilotMode.DRIVE

    fun setEnabled(enabled: Boolean) {
        orbEnabled = enabled
        main.post {
            if (enabled) ensureOrb() else {
                hideMenu()
                removeOrb()
            }
        }
    }

    fun setMode(mode: PilotMode) {
        currentMode = mode
        main.post {
            orbView?.modeBadge = mode.shortLabel
            orbView?.invalidate()
            if (menuExpanded) showMenu()
        }
    }

    fun setState(state: OrbVisualState) {
        visualState = state
        main.post {
            orbView?.setOrbState(state)
        }
    }

    fun showOrb() {
        if (!orbEnabled) return
        main.post { ensureOrb() }
    }

    fun hideAll() {
        main.post {
            hideMenu()
            removeOrb()
            removeCursor()
        }
    }

    /** Freefall signature: smoothly flies the glowing cursor orb to a target node with ripple + speech bubble. */
    fun flyToRect(rect: Rect, bubbleText: String, accentColor: Int = Color.parseColor("#2EE6D6"), isTap: Boolean = true) {
        main.post {
            val view = ensureCursor() ?: return@post
            view.flyTo(
                targetX = rect.exactCenterX(),
                targetY = rect.exactCenterY(),
                box = RectF(rect),
                bubble = bubbleText.take(64),
                color = accentColor,
                ripple = isTap,
            )
        }
    }

    /** Flies cursor to a screen coordinate (e.g. scroll start -> end or demo flight). */
    fun flyToPoint(x: Float, y: Float, bubbleText: String, accentColor: Int = Color.parseColor("#2EE6D6"), ripple: Boolean = false) {
        main.post {
            val view = ensureCursor() ?: return@post
            view.flyTo(x, y, null, bubbleText.take(64), accentColor, ripple)
        }
    }

    fun hideCursorDelayed(delayMs: Long = 1600L) {
        main.postDelayed({
            cursorView?.fadeOut()
        }, delayMs)
    }

    fun hideCursorNow() {
        main.post { removeCursor() }
    }

    /** Zero-key visual demo showing the Freefall-style flying companion cursor across the screen. */
    fun playDemoFlight() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        flyToPoint(w * 0.25f, h * 0.30f, "Reading screen safely…", Color.parseColor("#2EE6D6"), ripple = false)
        main.postDelayed({
            flyToRect(
                Rect((w * 0.18f).toInt(), (h * 0.45f).toInt(), (w * 0.82f).toInt(), (h * 0.53f).toInt()),
                "Target found — Guide ring ready",
                Color.parseColor("#F59E0B"),
                isTap = true,
            )
        }, 700)
        main.postDelayed({
            flyToPoint(w * 0.50f, h * 0.72f, "Tap ripple & bubble done!", Color.parseColor("#10B981"), ripple = true)
        }, 1600)
        main.postDelayed({
            hideCursorDelayed(600)
        }, 2300)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureOrb() {
        val windowManager = wm ?: return
        if (orbView != null) {
            orbView?.modeBadge = currentMode.shortLabel
            orbView?.setOrbState(visualState)
            return
        }
        val size = px(56)
        val dm = context.resources.displayMetrics
        val view = FloatingOrbView(context).apply {
            modeBadge = currentMode.shortLabel
            setOrbState(visualState)
        }
        val lp = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - size - px(8)
            y = (dm.heightPixels * 0.42f).toInt()
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        var longPressed = false
        val longPressRunnable = Runnable {
            if (!moved) {
                longPressed = true
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                hideMenu()
                PilotCommandBridge.triggerEmergencyStop()
            }
        }

        view.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    longPressed = false
                    main.postDelayed(longPressRunnable, 550)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downRawX).toInt()
                    val dy = (ev.rawY - downRawY).toInt()
                    if (abs(dx) > px(8) || abs(dy) > px(8)) {
                        moved = true
                        main.removeCallbacks(longPressRunnable)
                        hideMenu()
                        lp.x = (startX + dx).coerceIn(0, dm.widthPixels - size)
                        lp.y = (startY + dy).coerceIn(px(28), dm.heightPixels - size - px(36))
                        runCatching { windowManager.updateViewLayout(view, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPressRunnable)
                    if (moved) {
                        // Smooth edge snap
                        val targetX = if (lp.x + size / 2 < dm.widthPixels / 2) px(6) else dm.widthPixels - size - px(6)
                        ValueAnimator.ofInt(lp.x, targetX).apply {
                            duration = 180
                            interpolator = AccelerateDecelerateInterpolator()
                            addUpdateListener {
                                lp.x = it.animatedValue as Int
                                runCatching { windowManager.updateViewLayout(view, lp) }
                            }
                            start()
                        }
                    } else if (!longPressed && ev.action == MotionEvent.ACTION_UP) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapAt < 280) {
                            lastTapAt = 0L
                            hideMenu()
                            PilotCommandBridge.triggerOpenApp()
                        } else {
                            lastTapAt = now
                            main.postDelayed({
                                if (System.currentTimeMillis() - lastTapAt >= 260 && lastTapAt != 0L) {
                                    lastTapAt = 0L
                                    if (menuExpanded) hideMenu() else showMenu()
                                }
                            }, 270)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(view, lp)
            orbView = view
            orbParams = lp
        }
    }

    private fun showMenu() {
        val windowManager = wm ?: return
        val op = orbParams ?: return
        val dm = context.resources.displayMetrics
        hideMenu()

        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(8), px(6), px(8), px(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F0081020"))
                cornerRadius = 26 * d
                setStroke(px(1), Color.parseColor("#802EE6D6"))
            }
        }

        fun chip(label: String, tint: Int = Color.WHITE, onClick: () -> Unit) {
            bar.addView(TextView(context).apply {
                text = label
                textSize = 15f
                setTextColor(tint)
                gravity = Gravity.CENTER
                minWidth = px(38)
                minHeight = px(38)
                setPadding(px(8), px(4), px(8), px(4))
                setOnClickListener {
                    hideMenu()
                    onClick()
                }
            })
        }

        chip("🎙", Color.parseColor("#10B981")) { PilotCommandBridge.triggerQuickVoice() }
        chip("⌨", Color.parseColor("#2EE6D6")) { PilotCommandBridge.triggerQuickType() }
        chip("↓") { onQuickNav("scroll_down") }
        chip("↑") { onQuickNav("scroll_up") }
        chip("←") { onQuickNav("back") }
        chip(currentMode.shortLabel, Color.parseColor("#F59E0B")) {
            val next = PilotCommandBridge.triggerCycleMode()
            setMode(next)
            flyToPoint(dm.widthPixels / 2f, op.y + px(28).toFloat(), "Pilot mode: ${next.displayName}", Color.parseColor("#F59E0B"))
            hideCursorDelayed(1100)
        }
        chip("■", Color.parseColor("#FF4D6D")) { PilotCommandBridge.triggerEmergencyStop() }
        chip("⌂") { PilotCommandBridge.triggerOpenApp() }

        val onRight = op.x > dm.widthPixels / 2
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or if (onRight) Gravity.END else Gravity.START
            x = px(68)
            y = op.y.coerceIn(px(36), dm.heightPixels - px(100))
        }
        runCatching {
            windowManager.addView(bar, lp)
            menuView = bar
            menuExpanded = true
        }
    }

    private fun hideMenu() {
        menuView?.let { v -> runCatching { wm?.removeView(v) } }
        menuView = null
        menuExpanded = false
    }

    private fun removeOrb() {
        orbView?.stopAnim()
        orbView?.let { v -> runCatching { wm?.removeView(v) } }
        orbView = null
        orbParams = null
    }

    private fun ensureCursor(): CompanionCursorView? {
        val windowManager = wm ?: return null
        cursorView?.let { return it }
        val view = CompanionCursorView(context)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        return runCatching {
            windowManager.addView(view, lp)
            cursorView = view
            view
        }.getOrNull()
    }

    private fun removeCursor() {
        cursorView?.stopAnim()
        cursorView?.let { v -> runCatching { wm?.removeView(v) } }
        cursorView = null
    }

    /** Compact glowing draggable orb drawn on Canvas (zero bitmap allocations!). */
    private class FloatingOrbView(context: Context) : View(context) {
        var modeBadge: String = "D"
        private var state = OrbVisualState.IDLE
        private var phase = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#04060A")
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private var animator: ValueAnimator? = null

        init {
            startAnim()
        }

        fun setOrbState(next: OrbVisualState) {
            state = next
            invalidate()
        }

        fun startAnim() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 9000
                repeatCount = ValueAnimator.INFINITE
                interpolator = null
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stopAnim() {
            animator?.cancel()
            animator = null
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f - 4f
            val primary = when (state) {
                OrbVisualState.LISTENING -> Color.parseColor("#10B981")
                OrbVisualState.THINKING -> Color.parseColor("#818CF8")
                OrbVisualState.GUIDE -> Color.parseColor("#F59E0B")
                OrbVisualState.STOPPED -> Color.parseColor("#FF4D6D")
                OrbVisualState.ACTING -> Color.parseColor("#2EE6D6")
                OrbVisualState.IDLE -> Color.parseColor("#2EE6D6")
            }

            // Outer translucent dark plate
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#E6070B14")
            canvas.drawCircle(cx, cy, r, paint)

            // Rotating tick ring
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            val ringR = r * 0.88f
            for (i in 0 until 12) {
                val rad = (phase + i * 30f) * PI / 180.0
                paint.color = Color.argb(if (i % 3 == 0) 230 else 110, Color.red(primary), Color.green(primary), Color.blue(primary))
                val x1 = cx + cos(rad).toFloat() * (ringR - 4f)
                val y1 = cy + sin(rad).toFloat() * (ringR - 4f)
                val x2 = cx + cos(rad).toFloat() * ringR
                val y2 = cy + sin(rad).toFloat() * ringR
                canvas.drawLine(x1, y1, x2, y2, paint)
            }

            // Glowing inner core
            val pulse = 1f + sin(phase * 4f * PI / 180.0).toFloat() * 0.08f
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(85, Color.red(primary), Color.green(primary), Color.blue(primary))
            canvas.drawCircle(cx, cy, r * 0.72f * pulse, paint)
            paint.color = primary
            canvas.drawCircle(cx, cy, r * 0.48f * pulse, paint)

            // Crisp mode badge letter
            textPaint.textSize = r * 0.48f
            val fm = textPaint.fontMetrics
            canvas.drawText(modeBadge, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
        }
    }

    /** Freefall-style non-touchable animated cursor orb + target border + tap ripple + speech bubble. */
    private class CompanionCursorView(context: Context) : View(context) {
        private var curX = context.resources.displayMetrics.widthPixels * 0.85f
        private var curY = context.resources.displayMetrics.heightPixels * 0.45f
        private var targetBox: RectF? = null
        private var bubbleText = ""
        private var accent = Color.parseColor("#2EE6D6")
        private var rippleProgress = 1f
        private var viewAlpha = 0f

        private var flyAnim: ValueAnimator? = null
        private var rippleAnim: ValueAnimator? = null
        private var fadeAnim: ValueAnimator? = null

        private val d = context.resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f * d
            isFakeBoldText = true
        }

        fun flyTo(targetX: Float, targetY: Float, box: RectF?, bubble: String, color: Int, ripple: Boolean) {
            targetBox = box
            bubbleText = bubble
            accent = color
            fadeAnim?.cancel()
            viewAlpha = 1f

            val startX = curX
            val startY = curY
            flyAnim?.cancel()
            flyAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 320
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    val f = it.animatedValue as Float
                    curX = startX + (targetX - startX) * f
                    curY = startY + (targetY - startY) * f
                    invalidate()
                }
                start()
            }

            if (ripple) {
                rippleAnim?.cancel()
                rippleProgress = 0f
                rippleAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                    startDelay = 220
                    duration = 560
                    addUpdateListener {
                        rippleProgress = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            } else {
                rippleProgress = 1f
            }
            invalidate()
        }

        fun fadeOut() {
            fadeAnim?.cancel()
            fadeAnim = ValueAnimator.ofFloat(viewAlpha, 0f).apply {
                duration = 350
                addUpdateListener {
                    viewAlpha = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stopAnim() {
            flyAnim?.cancel()
            rippleAnim?.cancel()
            fadeAnim?.cancel()
        }

        override fun onDraw(canvas: Canvas) {
            if (viewAlpha <= 0.01f) return
            val a = (viewAlpha * 255).toInt().coerceIn(0, 255)
            val rC = Color.red(accent)
            val gC = Color.green(accent)
            val bC = Color.blue(accent)

            // Target highlight box
            targetBox?.let { rect ->
                val pad = 6f * d
                val expanded = RectF(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad)
                paint.style = Paint.Style.FILL
                paint.color = Color.argb((a * 0.14f).toInt(), rC, gC, bC)
                canvas.drawRoundRect(expanded, 14f * d, 14f * d, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.6f * d
                paint.color = Color.argb(a, rC, gC, bC)
                canvas.drawRoundRect(expanded, 14f * d, 14f * d, paint)
            }

            // Concentric tap ripple rings
            if (rippleProgress < 1f) {
                paint.style = Paint.Style.STROKE
                val rad1 = (16f + 42f * rippleProgress) * d
                val alpha1 = ((1f - rippleProgress) * a).toInt().coerceIn(0, 255)
                paint.strokeWidth = 3f * d
                paint.color = Color.argb(alpha1, rC, gC, bC)
                canvas.drawCircle(curX, curY, rad1, paint)

                val p2 = (rippleProgress - 0.18f).coerceIn(0f, 1f)
                val rad2 = (12f + 34f * p2) * d
                val alpha2 = ((1f - p2) * a * 0.7f).toInt().coerceIn(0, 255)
                paint.strokeWidth = 2f * d
                paint.color = Color.argb(alpha2, 255, 255, 255)
                canvas.drawCircle(curX, curY, rad2, paint)
            }

            // Flying companion cursor orb
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((a * 0.35f).toInt(), rC, gC, bC)
            canvas.drawCircle(curX, curY, 18f * d, paint)
            paint.color = Color.argb(a, rC, gC, bC)
            canvas.drawCircle(curX, curY, 9f * d, paint)
            paint.color = Color.argb(a, 255, 255, 255)
            canvas.drawCircle(curX, curY, 4.2f * d, paint)

            // Floating speech bubble pill
            if (bubbleText.isNotBlank()) {
                val padH = 12f * d
                val padV = 7f * d
                val tw = textPaint.measureText(bubbleText)
                val bw = tw + padH * 2f
                val bh = 18f * d + padV * 2f
                val bx = (curX - bw / 2f).coerceIn(10f * d, width - bw - 10f * d)
                val above = curY - bh - 26f * d
                val by = if (above > 32f * d) above else curY + 26f * d
                val bgRect = RectF(bx, by, bx + bw, by + bh)

                paint.style = Paint.Style.FILL
                paint.color = Color.argb((a * 0.94f).toInt(), 9, 15, 30)
                canvas.drawRoundRect(bgRect, bh / 2f, bh / 2f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.4f * d
                paint.color = Color.argb((a * 0.85f).toInt(), rC, gC, bC)
                canvas.drawRoundRect(bgRect, bh / 2f, bh / 2f, paint)

                textPaint.alpha = a
                val fm = textPaint.fontMetrics
                canvas.drawText(bubbleText, bx + padH, bgRect.centerY() - (fm.ascent + fm.descent) / 2f, textPaint)
            }
        }
    }
}
