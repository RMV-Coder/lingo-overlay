package dev.lingooverlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.roundToInt

fun Context.dp(value: Int) = (resources.displayMetrics.density * value).roundToInt()

fun TextView.applyCaptionStyle() {
    val prefs = context.getSharedPreferences("style", Context.MODE_PRIVATE)
    textSize = prefs.getInt("size", 20).toFloat()
    setTextColor(if (prefs.getBoolean("yellow", false)) Color.rgb(255, 227, 111) else Color.WHITE)
    setShadowLayer(3f, 0f, 1f, Color.BLACK)
    val alpha = prefs.getInt("opacity", 80) * 255 / 100
    background = GradientDrawable().apply {
        cornerRadius = context.dp(10).toFloat()
        setColor(Color.argb(alpha, 0, 0, 0))
    }
    setPadding(context.dp(14), context.dp(8), context.dp(14), context.dp(8))
    gravity = Gravity.CENTER
}

@SuppressLint("ClickableViewAccessibility")
class CaptionOverlay(private val context: Context) {
    private val manager = context.getSystemService(WindowManager::class.java)
    private val metrics get() = context.resources.displayMetrics
    private val label = object : TextView(context) {
        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            super.onLayout(changed, left, top, right, bottom)
            val content = getLayout() ?: return
            scrollTo(0, (content.height + paddingTop + paddingBottom - height).coerceAtLeast(0))
        }
    }.apply {
        applyCaptionStyle()
        text = "Loading offline captions…"
        maxHeight = 4 * lineHeight + paddingTop + paddingBottom
        maxWidth = (metrics.widthPixels * 0.92f).toInt()
        setOnTouchListener { _, event -> drag(event) }
    }
    private val layout = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        y = context.dp(88)
    }
    private var downX = 0f
    private var downY = 0f
    private var initialX = 0
    private var initialY = 0

    init {
        manager.addView(label, layout)
        label.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> reposition(layout.x, layout.y) }
    }

    private fun drag(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                initialX = layout.x
                initialY = layout.y
            }
            MotionEvent.ACTION_MOVE -> reposition(
                initialX + (event.rawX - downX).roundToInt(),
                initialY - (event.rawY - downY).roundToInt()
            )
        }
        return true
    }

    private fun reposition(x: Int, y: Int) {
        val half = ((metrics.widthPixels - label.width) / 2).coerceAtLeast(0)
        val safeX = x.coerceIn(-half, half)
        val safeY = clampOffset(y, metrics.heightPixels, label.height)
        if (layout.x == safeX && layout.y == safeY) return
        layout.x = safeX
        layout.y = safeY
        if (label.isAttachedToWindow) manager.updateViewLayout(label, layout)
    }

    fun rotate() {
        label.maxWidth = (metrics.widthPixels * 0.92f).toInt()
        reposition(layout.x, layout.y)
    }

    fun show(text: String) {
        label.text = text
        label.visibility = if (text.isBlank()) View.GONE else View.VISIBLE
    }

    fun remove() = manager.removeViewImmediate(label)
}
