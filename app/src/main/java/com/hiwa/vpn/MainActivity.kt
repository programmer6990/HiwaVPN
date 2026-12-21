package com.hiwa.vpn

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val background = Color.rgb(18, 14, 27)
        val purple = Color.rgb(174, 116, 255)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 40)
            setBackgroundColor(background)
        }

        val title = TextView(this).apply {
            text = "HIWA VPN"
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "اتصال امن، ساده و هوشمند"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 36)
        }
        val status = TextView(this).apply {
            text = "هنوز به سروری متصل نیستید"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 28)
        }
        val connect = Button(this).apply {
            text = "اتصال هوشمند"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(purple)
            setOnClickListener {
                Toast.makeText(
                    this@MainActivity,
                    "موتور WireGuard و منبع سرور هنوز باید پیکربندی شوند.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(status)
        root.addView(connect, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        setContentView(root)
    }
}
