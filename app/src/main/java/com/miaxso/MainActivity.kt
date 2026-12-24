package com.miaxso

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val bg = Color.rgb(7, 10, 25)
    private val cyan = Color.rgb(40, 220, 255)
    private val purple = Color.rgb(153, 80, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 36, 24, 24)
            setBackgroundColor(bg)
        }

        val logo = TextView(this).apply {
            text = "↻"
            textSize = 68f
            setTextColor(cyan)
            gravity = Gravity.CENTER
        }
        root.addView(logo, LinearLayout.LayoutParams(-1, 112))

        val title = TextView(this).apply {
            text = "Miax_so"
            textSize = 32f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Share anything. At incredible speed."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 28)
        }
        root.addView(subtitle)

        root.addView(actionCard("SEND FILES", "Choose photos, videos, apps and documents", cyan))
        root.addView(actionCard("RECEIVE FILES", "Discover nearby Miax_so devices", purple))
        root.addView(actionCard("MINI GAMES", "Snake and more offline HTML games", cyan))
        root.addView(actionCard("SETTINGS & ABOUT", "Your developer credits and app information", purple))

        val footer = TextView(this).apply {
            text = "© 2026 Miax_so — All rights reserved"
            textSize = 11f
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        }
        root.addView(footer)
        setContentView(root)
    }

    private fun actionCard(label: String, detail: String, accent: Int): TextView =
        TextView(this).apply {
            text = "$label\n$detail"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(20, 18, 20, 18)
            setBackgroundColor(Color.rgb(22, 27, 49))
            setOnClickListener {
                // Feature screens are added in the next implementation stage.
            }
            val params = LinearLayout.LayoutParams(-1, -2)
            params.setMargins(0, 8, 0, 8)
            // Keep the initial screen lightweight on low-memory devices.
            this.layoutParams = params
        }
}
