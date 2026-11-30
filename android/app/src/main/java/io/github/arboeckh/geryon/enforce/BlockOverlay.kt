package io.github.arboeckh.geryon.enforce

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.arboeckh.geryon.R
import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Layer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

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

    fun show(pkg: String, name: String, decision: Decision, onPray: (() -> Unit)? = null) {
        hide()
        val v = build(name, reason(decision), onPray)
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

    /** The same engraved page as the app: the pit, turning slowly, over what is held in it. */
    private fun build(name: String, reason: String?, onPray: (() -> Unit)?): View {
        val themed = ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Light)
        val dp = { v: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt() }
        val paper = context.getColor(R.color.paper)
        val ink = context.getColor(R.color.ink)
        val red = context.getColor(R.color.rubric)
        val bone = context.getColor(R.color.bone)
        val faded = context.getColor(R.color.faded)
        val roman = context.resources.getFont(R.font.fell_regular)
        val italic = context.resources.getFont(R.font.fell_italic)
        val caps = context.resources.getFont(R.font.fell_sc)

        fun label(words: String, face: Typeface, size: Float, color: Int, spacing: Float = 0f) = TextView(themed).apply {
            text = words
            typeface = face
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            letterSpacing = spacing
            gravity = Gravity.CENTER
        }

        fun button(words: String, filled: Boolean, onClick: () -> Unit) = TextView(themed).apply {
            text = words
            typeface = caps
            letterSpacing = 0.07f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (filled) 19f else 15f)
            setTextColor(if (filled) bone else faded)
            gravity = Gravity.CENTER
            minHeight = dp(if (filled) 56 else 48)
            if (filled) {
                // A block of ink with a hairline struck inside it.
                background = LayerDrawable(
                    arrayOf(
                        GradientDrawable().apply { setColor(ink) },
                        GradientDrawable().apply { setStroke(dp(1).coerceAtLeast(1), (bone and 0x00FFFFFF) or (0x8C shl 24)) },
                    ),
                ).apply { setLayerInset(1, dp(4), dp(4), dp(4), dp(4)) }
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        fun below(top: Int, width: Int = LinearLayout.LayoutParams.WRAP_CONTENT) =
            LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

        val pit = ImageView(themed).apply { setImageDrawable(PitEmblem(ink, paper)) }
        // The pit never quite stops turning.
        val turning = ObjectAnimator.ofFloat(pit, View.ROTATION, 0f, 360f).apply {
            duration = 240_000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
        }
        pit.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = turning.start()
            override fun onViewDetachedFromWindow(v: View) = turning.cancel()
        })

        val words = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(label(name, caps, 32f, ink, spacing = 0.07f))
            addView(label("is held below.", italic, 22f, ink), below(2))
            addView(RuleView(themed, ink, red), LinearLayout.LayoutParams(dp(220), dp(9)).apply { topMargin = dp(16) })
            if (reason != null) addView(label(reason, italic, 17f, red), below(16))
        }

        val page = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), dp(56), dp(32), dp(40))
            addView(View(themed), LinearLayout.LayoutParams(0, 0, 1f))
            addView(pit, LinearLayout.LayoutParams(dp(232), dp(232)))
            addView(words, below(28, LinearLayout.LayoutParams.MATCH_PARENT))
            addView(View(themed), LinearLayout.LayoutParams(0, 0, 1.4f))
            if (onPray != null) addView(button("Pray to unlock", true, onPray), below(0, LinearLayout.LayoutParams.MATCH_PARENT))
            addView(button("Leave it", false) { hide() }, below(6, LinearLayout.LayoutParams.MATCH_PARENT))
        }

        // Covered at once; then the page settles in.
        pit.alpha = 0f
        pit.scaleX = 0.86f
        pit.scaleY = 0.86f
        pit.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900).setInterpolator(DecelerateInterpolator(2f)).start()
        words.alpha = 0f
        words.translationY = dp(14).toFloat()
        words.animate().alpha(1f).translationY(0f).setStartDelay(250).setDuration(700).setInterpolator(DecelerateInterpolator(2f)).start()

        return FrameLayout(themed).apply {
            // Fully opaque: the blocked app opening and closing underneath must not show through.
            background = LayerDrawable(
                arrayOf(
                    ColorDrawable(paper),
                    // The shadow old paper gathers at its edges.
                    GradientDrawable().apply {
                        gradientType = GradientDrawable.RADIAL_GRADIENT
                        gradientRadius = context.resources.displayMetrics.heightPixels * 0.62f
                        colors = intArrayOf(0x00000000, 0x00000000, (ink and 0x00FFFFFF) or (0x2B shl 24))
                    },
                ),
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

    private fun reason(decision: Decision): String? = when (decision.layer) {
        Layer.Hard -> "${decision.sourceName ?: "This category"} is always blocked."
        Layer.Profile, Layer.Base -> "Say the prayer, and it may rise for a while."
        else -> null
    }
}

/**
 * The pit as the app draws it (ui/PitArt.kt), for a plain View: the limb, ledges of slanted
 * strokes crowding inward, and the black well.
 */
private class PitEmblem(private val ink: Int, private val paper: Int) : Drawable() {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ink
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val r = minOf(bounds.width(), bounds.height()) / 2f
        fun ring(radius: Float, width: Float) {
            line.strokeWidth = r * width
            canvas.drawCircle(cx, cy, r * radius, line)
        }
        ring(0.992f, 0.014f)
        ring(0.93f, 0.005f)
        val strokes = 96
        var outer = 0.86f
        repeat(7) { k ->
            val inner = outer * 0.84f
            val lean = tan(40f * PI.toFloat() / 180f) * (outer - inner) / ((outer + inner) / 2)
            val path = Path()
            repeat(strokes) { i ->
                val a = i * 2 * PI.toFloat() / strokes + k * 0.37f
                path.moveTo(cx + r * outer * cos(a), cy + r * outer * sin(a))
                path.lineTo(cx + r * inner * cos(a + lean), cy + r * inner * sin(a + lean))
            }
            line.strokeWidth = r * (0.006f + 0.0016f * k)
            canvas.drawPath(path, line)
            ring(outer, if (k == 0) 0.011f else 0.007f)
            outer = inner
        }
        // Darker all the way down.
        fill.shader = android.graphics.RadialGradient(
            cx, cy, r * 0.86f,
            intArrayOf((ink and 0x00FFFFFF) or (0xD9 shl 24), (ink and 0x00FFFFFF) or (0x40 shl 24), ink and 0x00FFFFFF),
            floatArrayOf(0.28f, 0.6f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r * 0.86f, fill)
        fill.shader = null
        fill.color = 0xFF070605.toInt()
        canvas.drawCircle(cx, cy, r * outer, fill)
        ring(outer, 0.008f)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** A rule thinning out to nothing at both ends, with a red lozenge at its middle. */
private class RuleView(context: Context, private val ink: Int, private val mark: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val y = height / 2f
        val cx = width / 2f
        val gap = height.toFloat()
        val clear = ink and 0x00FFFFFF
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = resources.displayMetrics.density
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, width.toFloat(), 0f,
            intArrayOf(clear, ink, ink, clear), floatArrayOf(0f, 0.3f, 0.7f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawLine(0f, y, cx - gap, y, paint)
        canvas.drawLine(cx + gap, y, width.toFloat(), y, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = mark
        val h = height * 0.4f
        canvas.drawPath(
            Path().apply {
                moveTo(cx, y - h)
                lineTo(cx + h, y)
                lineTo(cx, y + h)
                lineTo(cx - h, y)
                close()
            },
            paint,
        )
    }
}
