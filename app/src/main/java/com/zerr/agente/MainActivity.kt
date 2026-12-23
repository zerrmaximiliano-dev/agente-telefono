package com.zerr.agente

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var eyes: EyesView
    private lateinit var output: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val calmDown = Runnable { eyes.setMode(EyesView.Mode.IDLE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        eyes = EyesView(this)
        output = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        val input = EditText(this).apply {
            hint = "Escribí un pedido"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setSingleLine(true)
        }
        val send = Button(this).apply { text = "Enviar" }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(24, 24, 24, 24)
            addView(eyes, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(output, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(input, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(send, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(root)

        send.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener
            input.setText("")
            process(text)
        }
    }

    private fun process(text: String) {
        handler.removeCallbacks(calmDown)
        eyes.setMode(EyesView.Mode.THINKING)
        output.text = "Pensando..."

        handler.postDelayed({
            val result = Commands.run(this, text)
            output.text = result.message
            eyes.setMode(if (result.ok) EyesView.Mode.HAPPY else EyesView.Mode.DOUBT)
            handler.postDelayed(calmDown, 2000)
        }, 600)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
