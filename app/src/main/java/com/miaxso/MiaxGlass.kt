package com.miaxso

import android.graphics.Color
import android.graphics.drawable.GradientDrawable

/**
 * Lightweight Liquid-Glass inspired surfaces. Uses translucent layered gradients and
 * specular strokes so the design remains compatible with Android 6+ and both ARM ABIs.
 */
object MiaxGlass {
    private fun shape(
        colors: IntArray,
        stroke: Int,
        radius: Float,
        orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR
    ) = GradientDrawable(orientation, colors).apply {
        cornerRadius = radius
        setStroke(1, stroke)
    }

    fun background() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.rgb(9, 15, 35), Color.rgb(20, 24, 54), Color.rgb(8, 13, 30))
    ).apply { cornerRadius = 0f }

    fun surface() = shape(
        intArrayOf(0x42FFFFFF, 0x20B9DFFF, 0x301B1B42),
        0x66FFFFFF,
         thirtyDp()
    )

    fun button() = shape(
        intArrayOf(0x55FFFFFF, 0x334A78A8, 0x443A3975),
        0x77FFFFFF,
        thirtyDp()
    )

    private fun thirtyDp() = 30f
}
