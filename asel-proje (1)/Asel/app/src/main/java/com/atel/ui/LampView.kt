package com.atel.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.abs

/** Gece lambası: maskotun çevresindeki halkalar odadaki sesle büyür. XML'de de kullanılabilir. */
class LampView @JvmOverloads constructor(
    c: Context,
    attrs: AttributeSet? = null
) : FrameLayout(c, attrs) {

    val mascot = MascotView(c)

    var level = 0f
        set(v) {
            field = v.coerceIn(0f, 1f)
            invalidate()
        }

    private var shown = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        setWillNotDraw(false)
        addView(mascot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val pad = (22 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, pad)
    }

    override fun onDraw(c: Canvas) {
        shown += (level - shown) * .15f
        val base = minOf(width, height) / 2f
        p.color = when (mascot.mood) {
            MascotView.Mood.ALERT -> 0xFFFF4D6D.toInt()
            MascotView.Mood.HAPPY -> 0xFF3EC99E.toInt()
            MascotView.Mood.LOST -> 0xFF9CA5FF.toInt()
            else -> 0xFFFFCA4B.toInt()
        }
        for (i in 3 downTo 1) {
            p.alpha = 18 + (3 - i) * 14
            c.drawCircle(width / 2f, height / 2f, base * (.58f + i * .10f + shown * .06f * i), p)
        }
        if (abs(level - shown) > .005f) postInvalidateOnAnimation()
    }
}
