package com.bluemic.pa

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * 24-segment LED-style input level meter.
 * Displays MicService.level (0..100%; not calibrated dBFS).
 * Zero allocations during onDraw().
 */
internal class VuMeterView(context: Context) : View(context) {
    private val segmentCount = 24
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val radius = 4f * resources.displayMetrics.density
    private val gap = 3f * resources.displayMetrics.density

    private var trackColor = Color.parseColor("#334155")
    private val greenColor = Color.parseColor("#22C55E")
    private val yellowColor = Color.parseColor("#EAB308")
    private val redColor = Color.parseColor("#EF4444")

    var level: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, 100)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }

    var clipping: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    fun applyPalette(palette: UiPalette) {
        trackColor = palette.trackOff
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val defaultH = UiTheme.dp(context, 16)
        val w = resolveSize(UiTheme.dp(context, 240), widthMeasureSpec)
        val h = resolveSize(defaultH, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val totalGap = gap * (segmentCount - 1)
        val segW = ((w - totalGap) / segmentCount).coerceAtLeast(2f)
        val litCount = ((level / 100f) * segmentCount + 0.49f).toInt().coerceIn(0, segmentCount)

        for (i in 0 until segmentCount) {
            val left = i * (segW + gap)
            rect.set(left, 0f, left + segW, h)
            paint.color = when {
                i >= litCount -> trackColor
                clipping && i >= segmentCount - 4 -> redColor
                i >= 20 -> redColor
                i >= 15 -> yellowColor
                else -> greenColor
            }
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}
