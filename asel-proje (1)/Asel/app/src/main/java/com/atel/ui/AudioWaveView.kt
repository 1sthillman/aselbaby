package com.atel.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Sound-reactive multi-bar nursery waveform visualizer for ListenFragment.
 * Smoothly interpolates toward live amplitude [level] (0f..1f).
 */
class AudioWaveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var isActive: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var level: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private var smoothedLevel = 0f
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val barCount = 24
    private var barShader: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        barShader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(0xFF636AE8.toInt(), 0xFF9CA5FF.toInt(), 0xFFFF88A4.toInt(), 0xFF3EC99E.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val target = if (isActive) level.coerceAtLeast(0.08f) else 0.03f
        smoothedLevel += (target - smoothedLevel) * 0.22f

        val anim = ValueAnimator.areAnimatorsEnabled()
        val t = if (anim) (SystemClock.uptimeMillis() % 120_000L) / 1000f else 0.5f

        val cy = h / 2f
        val barWidth = (w * 0.72f) / (barCount * 1.6f)
        val gap = barWidth * 0.6f
        val totalW = barCount * barWidth + (barCount - 1) * gap
        val startX = (w - totalW) / 2f

        barPaint.shader = barShader
        barPaint.alpha = if (isActive) 235 else 95

        for (i in 0 until barCount) {
            val normPos = i.toFloat() / (barCount - 1)
            val envelope = sin(normPos * PI).toFloat().coerceAtLeast(0.2f)
            val ripple = if (isActive) {
                0.55f + 0.45f * sin(t * 5.5f + i * 0.55f)
            } else {
                0.4f + 0.25f * sin(t * 1.5f + i * 0.4f)
            }
            val barH = (h * 0.14f) + (h * 0.74f) * smoothedLevel * envelope * ripple
            val x = startX + i * (barWidth + gap)
            val top = cy - barH / 2f
            val bottom = cy + barH / 2f
            val r = barWidth / 2f
            canvas.drawRoundRect(x, top, x + barWidth, bottom, r, r, barPaint)
        }

        if (isActive) {
            ringPaint.color = 0xFF636AE8.toInt()
            ringPaint.strokeWidth = 3f
            ringPaint.alpha = (45 + smoothedLevel * 60).toInt().coerceIn(0, 255)
            val rx = w * 0.46f
            val ry = h * 0.44f
            canvas.drawRoundRect(
                w / 2f - rx, cy - ry,
                w / 2f + rx, cy + ry,
                h * 0.44f, h * 0.44f,
                ringPaint
            )
        }

        if (anim && isShown && (isActive || abs(smoothedLevel - target) > 0.005f)) {
            postInvalidateDelayed(33)
        }
    }
}
