package com.profegarci.widgetbcv

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        val info = TextView(this).apply {
            text = "Widget Dolar BCV activo.\nYa puedes agregarlo desde la lista de Widgets de tu pantalla de inicio."
            textSize = 16f
        }

        val btn = Button(this).apply {
            text = "Actualizar tasa ahora"
            setOnClickListener {
                val intent = Intent(this@MainActivity, BcvWidgetProvider::class.java).apply {
                    action = BcvWidgetProvider.ACTION_ACTUALIZAR
                }
                sendBroadcast(intent)
            }
        }

        layout.addView(info)
        layout.addView(btn)
        setContentView(layout)
    }
}
