package com.zerr.agente

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.WindowManager
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {

    private companion object {
        const val CRASH_FILE = "last_crash.txt"
        const val VOICE_REQUEST = 1001
        const val MODEL_REQUEST = 1002
        const val ITEM_MODEL = 1
        const val ITEM_API = 2
    }

    private lateinit var eyes: EyesView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private lateinit var llm: LlmEngine

    companion object {
        /** Motor compartido con el servicio que atiende al reloj. */
        var brain: LlmEngine? = null
    }
    private val handler = Handler(Looper.getMainLooper())
    private val calmDown = Runnable { eyes.setMode(EyesView.Mode.IDLE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()
        // Con el teclado abierto, la ventana se achica en vez de desplazarse: los ojos no se cortan.
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        llm = LlmEngine(this)
        brain = llm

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
        val menuButton = Button(this).apply { text = "≡" }

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(send, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(voice, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(menuButton, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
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

        if (llm.isInstalled()) {
            loadModel()
        } else {
            output.text = "Falta el modelo. Tocá Modelo y elegí el archivo .litertlm de Descargas."
        }

        send.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener
            input.setText("")
            process(text)
        }
        voice.setOnClickListener { startVoice() }
        menuButton.setOnClickListener { showMenu(menuButton) }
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

    private fun pickModel() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
        try {
            startActivityForResult(intent, MODEL_REQUEST)
        } catch (e: ActivityNotFoundException) {
            output.text = "No encontré un selector de archivos en el teléfono."
        }
    }

    /** Copia el archivo elegido a la memoria privada de la app y lo carga. */
    private fun copyAndLoadModel(uriString: android.net.Uri) {
        output.text = "Copiando el modelo... puede tardar un poco."
        Thread {
            try {
                contentResolver.openInputStream(uriString)?.use { source ->
                    llm.modelFile.outputStream().use { target -> source.copyTo(target) }
                } ?: error("No pude abrir el archivo elegido.")
                runOnUiThread { loadModel() }
            } catch (e: Exception) {
                runOnUiThread { output.text = "No pude copiar el modelo: ${e.javaClass.simpleName}" }
            }
        }.start()
    }

    private fun loadModel() {
        output.text = "Cargando el modelo... (unos segundos)"
        Thread {
            try {
                llm.load()
                runOnUiThread { showResult(true, "¡Hola, Max! ¿En qué puedo ayudarte?") }
            } catch (e: Exception) {
                runOnUiThread {
                    output.text = "No pude cargar el modelo: ${e.javaClass.simpleName}: ${e.message}"
                }
            }
        }.start()
    }

    /** Menú de configuración. Para agregar opciones, sumar un ítem y su caso en el when. */
    private fun showMenu(anchor: android.view.View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, ITEM_MODEL, 0, "Modelo")
            menu.add(0, ITEM_API, 1, "API de búsqueda")
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    ITEM_MODEL -> pickModel()
                    ITEM_API -> showKeyDialog()
                }
                true
            }
            show()
        }
    }

    /** Guarda la clave de búsqueda web (Tavily) en la memoria privada de la app. */
    private fun showKeyDialog() {
        val field = EditText(this).apply {
            hint = "Clave de Tavily"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Clave de búsqueda web")
            .setView(field)
            .setPositiveButton("Guardar") { _, _ ->
                WebSearch.saveKey(this, field.text.toString())
                output.text = "Clave guardada."
            }
            .setNegativeButton("Cancelar", null)
            .show()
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
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            VOICE_REQUEST -> {
                val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!text.isNullOrBlank()) {
                    input.setText(text)
                    process(text)
                }
            }
            MODEL_REQUEST -> data?.data?.let { copyAndLoadModel(it) }
        }
    }

    private fun process(text: String) {
        handler.removeCallbacks(calmDown)
        eyes.setMode(EyesView.Mode.THINKING)
        output.text = "Pensando..."

        if (llm.isReady()) {
            // El modelo interpreta el pedido y ejecuta la herramienta que elija.
            Thread {
                val (ok, message) = try {
                    true to llm.ask(text)
                } catch (e: Exception) {
                    false to "No pude procesar el pedido: ${e.javaClass.simpleName}"
                }
                runOnUiThread { showResult(ok, message) }
            }.start()
        } else {
            // Respaldo: reglas fijas mientras el modelo no está cargado.
            handler.postDelayed({
                val result = try {
                    Commands.run(this, text)
                } catch (e: Exception) {
                    Commands.Result(false, "Error interno: ${e.javaClass.simpleName}")
                }
                showResult(result.ok, result.message)
            }, 600)
        }
    }

    private fun showResult(ok: Boolean, message: String) {
        output.text = message
        eyes.setMode(if (ok) EyesView.Mode.HAPPY else EyesView.Mode.DOUBT)
        handler.removeCallbacks(calmDown)
        handler.postDelayed(calmDown, if (ok) 4500L else 2000L)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        brain = null
        llm.close()
        super.onDestroy()
    }
}
