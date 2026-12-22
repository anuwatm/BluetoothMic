package com.bluemic.pa

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity

internal data class UiPalette(
    val isLight: Boolean,
    val bg: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val border: Int,
    val primary: Int,
    val primaryLight: Int,
    val primaryDark: Int,
    val text: Int,
    val secondary: Int,
    val active: Int,
    val activeFill: Int,
    val warning: Int,
    val stop: Int,
    val trackOff: Int,
    val onAccent: Int
)

internal enum class UiPreset(
    val label: String,
    val gainPct: Int,
    val volumePct: Int
) {
    PA_SAFE("PA Safe", 50, 25),
    INDOOR("Indoor", 60, 35),
    OUTDOOR("Outdoor", 80, 50),
    CUSTOM("กำหนดเอง", -1, -1)
}

internal object UiTheme {
    val DARK = UiPalette(
        isLight = false,
        bg = Color.parseColor("#090F1C"),
        surface = Color.parseColor("#141F31"),
        surfaceAlt = Color.parseColor("#1B2942"),
        border = Color.parseColor("#30435C"),
        primary = Color.parseColor("#2563EB"),
        primaryLight = Color.parseColor("#38BDF8"),
        primaryDark = Color.parseColor("#1745BC"),
        text = Color.parseColor("#F1F5F9"),
        secondary = Color.parseColor("#A5B4C8"),
        active = Color.parseColor("#22C55E"),
        activeFill = Color.parseColor("#047857"),
        warning = Color.parseColor("#EAB308"),
        stop = Color.parseColor("#B91C1C"),
        trackOff = Color.parseColor("#334155"),
        onAccent = Color.WHITE
    )

    val LIGHT = UiPalette(
        isLight = true,
        bg = Color.parseColor("#EDF2F8"),
        surface = Color.parseColor("#FFFFFF"),
        surfaceAlt = Color.parseColor("#E2EAF4"),
        border = Color.parseColor("#B9C9DC"),
        primary = Color.parseColor("#1D4ED8"),
        primaryLight = Color.parseColor("#2563EB"),
        primaryDark = Color.parseColor("#1E3A8A"),
        text = Color.parseColor("#152238"),
        secondary = Color.parseColor("#475569"),
        active = Color.parseColor("#15803D"),
        activeFill = Color.parseColor("#047857"),
        warning = Color.parseColor("#A16207"),
        stop = Color.parseColor("#B91C1C"),
        trackOff = Color.parseColor("#CBD5E1"),
        onAccent = Color.WHITE
    )

    fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun cardDrawable(ctx: Context, p: UiPalette, radiusDp: Int = 18): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setColor(p.surface)
            setStroke(dp(ctx, 1), p.border)
        }

    fun buttonDrawable(
        ctx: Context,
        fillColor: Int,
        strokeColor: Int? = null,
        radiusDp: Int = 12
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(ctx, radiusDp).toFloat()
        setColor(fillColor)
        if (strokeColor != null) setStroke(dp(ctx, 1), strokeColor)
    }

    fun micCircleDrawable(
        ctx: Context,
        startColor: Int,
        endColor: Int,
        haloColor: Int
    ): LayerDrawable {
        val inset = dp(ctx, 10)
        val halo = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(haloColor)
        }
        val core = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(startColor, endColor)
        ).apply {
            shape = GradientDrawable.OVAL
        }
        return LayerDrawable(arrayOf(halo, core)).apply {
            setLayerInset(1, inset, inset, inset, inset)
            setLayerGravity(1, Gravity.CENTER)
        }
    }
}
