package com.atel.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

/**
 * Dreamy sky & nursery aurora backdrop that softly adapts between
 * Morning Cloud (light mode) and Starry Midnight Nursery (dark mode).
 */
class NurseryBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var bgShader: Shader? = null
    private var orb1Shader: Shader? = null
    private var orb2Shader: Shader? = null

    private val stars = arrayOf(
        floatArrayOf(0.14f, 0.11f, 3.2f, 0.0f),
        floatArrayOf(0.84f, 0.09f, 4.0f, 1.4f),
        floatArrayOf(0.28f, 0.22f, 2.6f, 2.7f),
        floatArrayOf(0.72f, 0.26f, 3.0f, 3.9f),
        floatArrayOf(0.91f, 0.41f, 2.8f, 0.8f),
        floatArrayOf(0.09f, 0.48f, 3.4f, 2.1f),
        floatArrayOf(0.62f, 0.13f, 2.5f, 4.5f)
    )

    private fun isNightMode(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val night = isNightMode()
        bgShader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(
                if (night) 0xFF151330.toInt() else 0xFFF7F4FF.toInt(),
                if (night) 0xFF1F1B44.toInt() else 0xFFFFF4F6.toInt(),
                if (night) 0xFF172246.toInt() else 0xFFEEF6FF.toInt()
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        orb1Shader = RadialGradient(
            w * 0.85f, h * 0.14f, w * 0.55f,
            if (night) 0x38636AE8 else 0x35B8BFFF,
            0x00000000,
            Shader.TileMode.CLAMP
        )

        orb2Shader = RadialGradient(
            w * 0.15f, h * 0.65f, w * 0.6f,
            if (night) 0x28FF88A4 else 0x30FFD4DF,
            0x00000000,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        bgPaint.shader = bgShader
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        orbPaint.shader = orb1Shader
        canvas.drawCircle(w * 0.85f, h * 0.14f, w * 0.55f, orbPaint)

        orbPaint.shader = orb2Shader
        canvas.drawCircle(w * 0.15f, h * 0.65f, w * 0.6f, orbPaint)

        val night = isNightMode()
        val anim = ValueAnimator.areAnimatorsEnabled()
        val t = if (anim) (SystemClock.uptimeMillis() % 60_000L) / 1000f else 0f

        starPaint.color = if (night) 0xFFFFE680.toInt() else 0xFF9CA5FF.toInt()
        for (star in stars) {
            val pulse = 0.45f + 0.55f * ((sin(t * 1.6f + star[3]) + 1f) * 0.5f)
            starPaint.alpha = ((if (night) 130 else 65) * pulse).toInt()
            val sx = star[0] * w
            val sy = star[1] * h
            val r = star[2] * resources.displayMetrics.density * (0.75f + 0.25f * pulse)
            canvas.drawCircle(sx, sy, r, starPaint)
        }

        if (anim && isShown) {
            postInvalidateDelayed(60)
        }
    }
}
