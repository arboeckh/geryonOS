package io.github.arboeckh.geryon.enforce

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.arboeckh.geryon.R

/**
 * Full-screen block notice drawn by the accessibility service itself
 * (TYPE_ACCESSIBILITY_OVERLAY), so it covers a blocked app the moment it appears,
 * with no activity launch in between and no overlay permission needed.
 */
class BlockOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: View? = null

    /** Package the overlay is currently shown for, or null if hidden. */
    var shownFor: String? = null
        private set

    fun show(pkg: String, name: String) {
        hide()
        val v = build(name)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        windowManager.addView(v, params)
        view = v
        shownFor = pkg
    }

    fun hide() {
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        shownFor = null
    }

    /** The same page as home: the cross in its light, the name of what is held, and the way out. */
    private fun build(name: String): View {
        val themed = ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Light)
        val dp = { v: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt() }
        val ink = context.getColor(R.color.ink)

        val title = TextView(themed).apply {
            text = name
            typeface = Typeface.SERIF
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            gravity = Gravity.CENTER
        }
        val leave = TextView(themed).apply {
            text = context.getString(R.string.block_leave)
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            minHeight = dp(52)
            minWidth = dp(180)
            background = GradientDrawable().apply {
                setColor(0xFFFFFFFF.toInt())
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1).coerceAtLeast(1), 0x4DB0842A)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { hide() }
        }

        val light = SunView(themed)
        val page = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), dp(48), dp(32), dp(56))
            addView(View(themed), LinearLayout.LayoutParams(0, 0, 1f))
            addView(light, LinearLayout.LayoutParams(dp(320), dp(320)))
            addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(View(themed), LinearLayout.LayoutParams(0, 0, 1.3f))
            addView(leave, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        // Covered at once; then the light settles in.
        light.alpha = 0f
        light.animate().alpha(1f).setDuration(900).setInterpolator(DecelerateInterpolator(2f)).start()

        return FrameLayout(themed).apply {
            // Fully opaque: the blocked app opening and closing underneath must not show through.
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFFDFBF6.toInt(), 0xFFF8F0DE.toInt()),
            )
            isFocusable = true
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) hide()
                keyCode == KeyEvent.KEYCODE_BACK
            }
            addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
    }
}

/** The cross in its circle of light (ui/SunCross.kt), for a plain View. It breathes. */
private class SunView(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Cut in a square 100 on a side. */
    private val cross = Path().apply {
        moveTo(45.4f, 16f); lineTo(54.6f, 16f); lineTo(53f, 34.6f); lineTo(70f, 32.8f); lineTo(70f, 42.2f)
        lineTo(53f, 40.4f); lineTo(55f, 85f); lineTo(45f, 85f); lineTo(47f, 40.4f); lineTo(30f, 42.2f)
        lineTo(30f, 32.8f); lineTo(47f, 34.6f); close()
    }

    private var breath = 0f
    private val breathing = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3_500
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
            breath = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        breathing.start()
    }

    override fun onDetachedFromWindow() {
        breathing.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val disc = width * 0.5f
        fun glowing(radius: Float, colors: IntArray, stops: FloatArray) {
            fill.shader = RadialGradient(cx, cy, radius, colors, stops, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius, fill)
        }
        glowing(
            width * (0.46f + 0.04f * breath),
            intArrayOf(0x73DEAA46, 0x2EDEAA46, 0x00DEAA46),
            floatArrayOf(0f, 0.55f, 1f),
        )
        glowing(
            disc * (0.48f + 0.05f * breath),
            intArrayOf(0xFFFFE9AC.toInt(), 0xFFEDBE5A.toInt(), 0xFFDDA640.toInt(), 0xFFEFC769.toInt(), 0x00EFC769),
            floatArrayOf(0f, 0.3f, 0.56f, 0.78f, 1f),
        )
        canvas.save()
        canvas.translate(cx - disc / 2, cy - disc / 2)
        canvas.scale(disc / 100f, disc / 100f)
        glow.color = 0xFFFFFFFF.toInt()
        // The shadow's radius is in pixels whatever the canvas is scaled by.
        glow.setShadowLayer(disc * (0.07f + 0.03f * breath), 0f, 0f, 0xFFFFFFFF.toInt())
        canvas.drawPath(cross, glow)
        glow.clearShadowLayer()
        glow.style = Paint.Style.STROKE
        glow.strokeWidth = 1.1f
        glow.color = 0x99784B05.toInt()
        canvas.drawPath(cross, glow)
        glow.style = Paint.Style.FILL
        canvas.restore()
    }
}
