package com.zerr.agente.wear

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import java.util.Locale

/** Reloj: muestra los ojos, escucha el pedido y lo manda al teléfono por Bluetooth. */
class MainActivity : Activity(), MessageClient.OnMessageReceivedListener, TextToSpeech.OnInitListener {

    private companion object {
        const val VOICE_REQUEST = 1
        const val PATH_REQUEST = "/agente/pedido"     // reloj -> teléfono
        const val PATH_RESPONSE = "/agente/respuesta" // teléfono -> reloj
    }

    private lateinit var eyes: EyesView
    private lateinit var text: TextView
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())
    private val calmDown = Runnable { eyes.setMode(EyesView.Mode.IDLE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        eyes = EyesView(this)
        text = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        val talk = Button(this).apply { text = "Hablar" }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(16, 16, 16, 16)
            addView(eyes, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(text, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(talk, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(root)

        text.text = "Tocá Hablar y pedí algo."
        talk.setOnClickListener { startVoice() }
    }

    override fun onResume() {
        super.onResume()
        Wearable.getMessageClient(this).addListener(this)
    }

    override fun onPause() {
        Wearable.getMessageClient(this).removeListener(this)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale("es", "AR")
    }

    private fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Decí tu pedido")
        try {
            startActivityForResult(intent, VOICE_REQUEST)
        } catch (e: Exception) {
            show("Este reloj no tiene reconocimiento de voz.", false)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VOICE_REQUEST && resultCode == RESULT_OK) {
            val pedido = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!pedido.isNullOrBlank()) enviar(pedido)
        }
    }

    /** Manda el pedido al teléfono más cercano por Bluetooth. */
    private fun enviar(pedido: String) {
        text.text = "Pensando..."
        eyes.setMode(EyesView.Mode.THINKING)
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { nodes ->
                val telefono = nodes.firstOrNull()
                if (telefono == null) {
                    show("No encuentro el teléfono. Acercalo.", false)
                    return@addOnSuccessListener
                }
                Wearable.getMessageClient(this)
                    .sendMessage(telefono.id, PATH_REQUEST, pedido.toByteArray(Charsets.UTF_8))
                    .addOnFailureListener { show("No pude enviar el pedido.", false) }
            }
            .addOnFailureListener { show("No pude buscar el teléfono.", false) }
    }

    /** Llega la respuesta del teléfono. Este callback corre en un hilo de fondo. */
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != PATH_RESPONSE) return
        val respuesta = String(event.data, Charsets.UTF_8)
        runOnUiThread { show(respuesta, true) }
    }

    private fun show(msg: String, ok: Boolean) {
        text.text = msg
        eyes.setMode(if (ok) EyesView.Mode.HAPPY else EyesView.Mode.DOUBT)
        if (ok) tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "respuesta")
        handler.removeCallbacks(calmDown)
        handler.postDelayed(calmDown, if (ok) 4500L else 2000L)
    }
}
