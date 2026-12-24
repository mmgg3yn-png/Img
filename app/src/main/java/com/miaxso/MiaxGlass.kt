package com.miaxso

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable

/**
 * Miax_so glass surfaces.
 *
 * Uses layered translucent gradients, a soft top reflection, inner/outer hairlines
 * and native ripple feedback. This deliberately avoids blurring the card's own
 * contents; true backdrop blur is not available to classic Views on API 23-30.
 */
object MiaxGlass {
    private const val CARD_RADIUS = 28f
    private const val BUTTON_RADIUS = 24f

    private fun gradient(
        colors: IntArray,
        radius: Float,
        orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR
    ) = GradientDrawable(orientation, colors).apply {
        cornerRadius = radius
    }

    private fun glass(
        colors: IntArray,
        radius: Float,
        border: Int,
        highlight: Int
    ): LayerDrawable {
        val body = gradient(colors, radius).apply {
            setStroke(1, border)
        }
        val reflection = gradient(
            intArrayOf(highlight, 0x12FFFFFF, 0x00FFFFFF),
            radius,
            GradientDrawable.Orientation.TOP_BOTTOM
        )
        val innerEdge = gradient(
            intArrayOf(0x00FFFFFF, 0x00FFFFFF),
            radius
        ).apply {
            setStroke(1, 0x22FFFFFF)
        }
        return LayerDrawable(arrayOf(body, reflection, innerEdge))
    }

    fun background() = LayerDrawable(arrayOf(
        gradient(
            intArrayOf(0xFF070B19.toInt(), 0xFF111B35.toInt(), 0xFF080D20.toInt()),
            0f
        ),
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0x2639DFFF, 0x083F5BFF, 0x0039DFFF)
        ).apply { cornerRadius = 0f }
    ))

    fun surface() = glass(
        intArrayOf(0x4AFFFFFF, 0x263D7390, 0x35202B55),
        CARD_RADIUS,
        0x70FFFFFF,
        0x38FFFFFF
    )

    fun button() = RippleDrawable(
        ColorStateList.valueOf(0x447BEAFF),
        glass(
            intArrayOf(0x62FFFFFF, 0x3A4776A8, 0x503B3978),
            BUTTON_RADIUS,
            0x99FFFFFF.toInt(),
            0x48FFFFFF
        ),
        gradient(intArrayOf(Color.WHITE, Color.WHITE), BUTTON_RADIUS)
    )
}
