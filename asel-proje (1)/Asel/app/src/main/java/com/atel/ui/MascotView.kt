package com.atel.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.min
import kotlin.math.sin

/** Asel maskotu - Modern, sevimli bebek telsizi karakteri. 100×100 birimlik uzayda çizilir. */
class MascotView @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    enum class Mood(val label: String) {
        CALM("Asel dinliyor"), HAPPY("Bağlı"), ALERT("Bebek ağlıyor"), LOST("Bağlantı koptu"), SLEEP("Asel uyuyor")
    }

    var mood = Mood.CALM
        set(v) { field = v; contentDescription = v.label; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val body = LinearGradient(0f, 20f, 0f, 94f, 0xFFFFE680.toInt(), 0xFFFFC93C.toInt(), Shader.TileMode.CLAMP)

    private fun fill(color: Long) = p.apply { shader = null; style = Paint.Style.FILL; this.color = color.toInt() }
    private fun line(w: Float, color: Long = INK) = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = w }
    private fun Canvas.box(x: Float, y: Float, w: Float, h: Float, r: Float, paint: Paint) = drawRoundRect(x, y, x + w, y + h, r, r, paint)
    private fun Canvas.oval(cx: Float, cy: Float, rx: Float, ry: Float, color: Long) = drawOval(cx - rx, cy - ry, cx + rx, cy + ry, fill(color))
    private fun Canvas.curve(x0: Float, y0: Float, qx: Float, qy: Float, x1: Float, y1: Float) {
        path.rewind(); path.moveTo(x0, y0); path.quadTo(qx, qy, x1, y1); drawPath(path, line(2.4f))
    }

    override fun onDraw(c: Canvas) {
        // Sistemde animasyonlar kapalıysa maskot sabit durur.
        val moving = ValueAnimator.areAnimatorsEnabled()
        val t = if (moving) SystemClock.uptimeMillis() % 3_600_000L / 1000f else 1f
        val alert = mood == Mood.ALERT
        val lost = mood == Mood.LOST
        val s = min(width, height) / 108f
        c.translate((width - 100 * s) / 2, (height - 100 * s) / 2); c.scale(s, s)
        c.translate(0f, if (alert) sin(t * 28) * 1.4f else sin(t * 2) * 1.2f)
        c.rotate(if (alert) sin(t * 26) * 2.2f else if (lost) -4f else sin(t * 1.3f) * 1.2f, 50f, 52f)

        val tip = 27f + if (lost) -6f else sin(t * 2.6f) * 3
        c.drawLine(33f, 24f, tip, 7f, line(3.6f, DEEP))
        c.drawCircle(tip, 4f, 5f, fill(if (alert) 0xFFFF4D6D else if (lost || mood == Mood.SLEEP) 0xFFB4AEDB else 0xFF46D9A3))
        for (x in floatArrayOf(7.5f, 92.5f)) c.box(x - 4.2f, 43f, 8.4f, 17f, 4.2f, fill(PINK))
        c.box(14f, 23.6f, 72f, 74f, 27f, fill(DEEP))
        c.box(14f, 20f, 72f, 74f, 27f, fill(0xFFFFC93C).apply { shader = body })
        c.oval(29f, 28.5f, 10f, 4.5f, 0x78FFFFFF)
        c.box(23f, 30.6f, 54f, 44f, 19f, fill(0xFFE8C77B))
        c.box(23f, 29f, 54f, 44f, 19f, fill(0xFFFFF8EA))

        val blink = if (moving && t % 4.2f < .14f) .12f else 1f
        for (x in floatArrayOf(38.5f, 61.5f)) when (mood) {
            Mood.HAPPY -> c.curve(x - 4.6f, 48.5f, x, 41.5f, x + 4.6f, 48.5f)
            Mood.SLEEP -> c.curve(x - 4.6f, 46f, x, 52f, x + 4.6f, 46f)
            else -> {
                c.oval(x, 47f, if (alert) 5f else 4.3f, (if (alert) 6.8f else 5.6f) * blink, INK)
                if (blink == 1f) c.oval(x + 1.3f, 44.8f, 1.5f, 1.5f, WHITE)
            }
        }
        // Endişeli kaş: iç uçlar YUKARIDA (prototipte aşağıdaydı, maskot kızgın görünüyordu).
        if (alert || lost) {
            c.drawLine(32.5f, 39.5f, 43f, 36f, line(2.5f))
            c.drawLine(67.5f, 39.5f, 57f, 36f, line(2.5f))
        }
        when (mood) {
            Mood.CALM -> c.curve(46f, 58.5f, 50f, 62.3f, 54f, 58.5f)
            Mood.HAPPY -> { c.drawArc(43.5f, 49f, 56.5f, 65f, 0f, 180f, true, fill(INK)); c.oval(50f, 62.5f, 3.4f, 2f, PINK) }
            Mood.ALERT -> { c.oval(50f, 61f, 4f, 4.8f, INK); c.oval(50f, 63f, 2.3f, 1.8f, PINK) }
            Mood.LOST -> c.curve(44.5f, 62.5f, 50f, 57.2f, 55.5f, 62.5f)
            Mood.SLEEP -> c.oval(50f, 59.4f, 2.6f, 2.2f, INK)
        }
        for (x in floatArrayOf(31f, 69f)) c.oval(x, 60f, 5.2f, 3f, if (lost) 0x77FF8FB8 else 0xCCFF8FB8)
        if (lost) c.oval(33f, 56.5f, 2.2f, 3.2f, SKY)
        if (alert) c.oval(80f, 36f, 3f, 4.6f, SKY)
        if (mood == Mood.SLEEP) {
            val drift = (t * 0.7f) % 1f
            val zy = 24f - drift * 14f
            val alpha = ((1f - drift) * 210).toInt().coerceIn(0, 255)
            p.apply {
                shader = null
                style = Paint.Style.FILL
                color = 0xFF9CA5FF.toInt()
                this.alpha = alpha
                textSize = 11f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
            c.drawText("z", 74f + sin(t * 2f) * 2f, zy, p)
            p.textSize = 8f
            c.drawText("z", 82f, zy + 7f, p)
            p.alpha = 255
        }
        for (x in floatArrayOf(38f, 46f, 54f)) c.box(x, 80f, 8f, 4f, 2f, fill(0xAAF0A500))

        if (moving && isShown) postInvalidateDelayed(33)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) invalidate()
    }

    private companion object {
        const val INK = 0xFF2D2A5A; const val DEEP = 0xFFF0A500; const val PINK = 0xFFFF8FB8
        const val SKY = 0xFF5CC8FF; const val WHITE = 0xFFFFFFFF
    }
}
