package com.zerr.agente

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {

    private companion object {
        const val CRASH_FILE = "last_crash.txt"
        const val VOICE_REQUEST = 1001
    }

    private lateinit var eyes: EyesView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private val handler = Handler(Looper.getMainLooper())
    private val calmDown = Runnable { eyes.setMode(EyesView.Mode.IDLE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()

        eyes = EyesView(this)
        output = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        input = EditText(this).apply {
            hint = "Escribí un pedido"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setSingleLine(true)
        }
        val send = Button(this).apply { text = "Enviar" }
        val voice = Button(this).apply { text = "Hablar" }

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(send, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(voice, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(24, 24, 24, 24)
            addView(eyes, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(output, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(input, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(buttons, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(root)

        showPreviousCrash()

        send.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener
            input.setText("")
            process(text)
        }
        voice.setOnClickListener { startVoice() }
    }

    /** Guarda el error si la app se cae, para mostrarlo en el próximo inicio. */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                File(filesDir, CRASH_FILE).writeText(error.stackTraceToString().take(3000))
            } catch (e: Exception) {
                // Si no se puede guardar, seguimos con el comportamiento normal.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun showPreviousCrash() {
        val file = File(filesDir, CRASH_FILE)
        if (file.exists()) {
            output.text = "La app se cerró la vez anterior. Error:\n" + file.readText().take(800)
            file.delete()
        }
    }

    private fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Decí tu pedido")
        try {
            startActivityForResult(intent, VOICE_REQUEST)
        } catch (e: ActivityNotFoundException) {
            output.text = "Este teléfono no tiene reconocimiento de voz disponible."
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VOICE_REQUEST && resultCode == RESULT_OK) {
            val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) {
                input.setText(text)
                process(text)
            }
        }
    }

    private fun process(text: String) {
        handler.removeCallbacks(calmDown)
        eyes.setMode(EyesView.Mode.THINKING)
        output.text = "Pensando..."

        handler.postDelayed({
            val result = try {
                Commands.run(this, text)
            } catch (e: Exception) {
                Commands.Result(false, "Error interno: ${e.javaClass.simpleName}")
            }
            output.text = result.message
            eyes.setMode(if (result.ok) EyesView.Mode.HAPPY else EyesView.Mode.DOUBT)
            handler.postDelayed(calmDown, if (result.ok) 4500L else 2000L)
        }, 600)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
