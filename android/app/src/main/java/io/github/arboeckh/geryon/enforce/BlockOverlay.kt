package io.github.arboeckh.geryon.enforce

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.arboeckh.geryon.R
import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Layer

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

    /** The same engraved page as the app: ink on paper inside a double border. */
    private fun build(name: String, reason: String?, onPray: (() -> Unit)?): View {
        val themed = ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Light)
        val dp = { v: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt() }
        val paper = context.getColor(R.color.paper)
        val ink = context.getColor(R.color.ink)
        val red = context.getColor(R.color.rubric)
        val roman = context.resources.getFont(R.font.fell_regular)
        val italic = context.resources.getFont(R.font.fell_italic)
        val caps = context.resources.getFont(R.font.fell_sc)

        fun label(words: String, face: Typeface, size: Float, color: Int) = TextView(themed).apply {
            text = words
            typeface = face
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            gravity = Gravity.CENTER
        }

        fun button(words: String, filled: Boolean, onClick: () -> Unit) = Button(themed).apply {
            text = words
            typeface = caps
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTextColor(if (filled) context.getColor(R.color.bone) else ink)
            background = GradientDrawable().apply {
                setColor(if (filled) ink else paper)
                setStroke(dp(2), ink)
            }
            stateListAnimator = null
            minHeight = dp(52)
            setOnClickListener { onClick() }
        }
        val wide = { LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) } }

        val page = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
            background = GradientDrawable().apply {
                setColor(paper)
                setStroke(dp(2), ink)
            }
            addView(label("$name is held below.", roman, 34f, ink))
            if (reason != null) {
                addView(label(reason, italic, 19f, red).apply { setPadding(0, dp(14), 0, dp(24)) })
            }
            if (onPray != null) addView(button("Pray to unlock", true, onPray), wide())
            addView(button("Leave it", false) { hide() }, wide())
        }

        return FrameLayout(themed).apply {
            // Fully opaque: the blocked app opening and closing underneath must not show through.
            setBackgroundColor(paper)
            setPadding(dp(14), dp(40), dp(14), dp(40))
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
        Layer.Profile, Layer.Base -> "Blocked by the ${decision.sourceName ?: "active"} profile. Say the prayer to unlock it for a while."
        else -> null
    }
}
