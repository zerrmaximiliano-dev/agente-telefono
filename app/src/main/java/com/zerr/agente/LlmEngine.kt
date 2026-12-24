package com.zerr.agente

import android.content.Context
import com.google.ai.edge.litertlm.*
import java.io.File

/**
 * Carga Gemma 4 E2B (archivo .litertlm) y le pide que interprete pedidos.
 * El modelo elige la herramienta; la app la ejecuta.
 */
class LlmEngine(private val context: Context) {

    private var engine: Engine? = null

    val modelFile: File
        get() = File(context.filesDir, "model.litertlm")

    fun isInstalled(): Boolean = modelFile.exists()

    fun isReady(): Boolean = engine != null

    /** Carga el modelo en memoria. Bloqueante: llamar desde un hilo de fondo. */
    fun load() {
        val eng = Engine(
            EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU()
            )
        )
        eng.initialize()
        engine = eng
    }

    /** Envía el pedido al modelo, que ejecuta las herramientas necesarias. */
    fun ask(text: String): String {
        val eng = engine ?: error("El modelo todavía no está cargado.")
        val conversation = eng.createConversation(
            ConversationConfig(
                tools = listOf(tool(AgentTools(context)))
            )
        )
        val prompt = "Sos un asistente de voz en español. Si el pedido requiere una acción, " +
            "usá la herramienta correspondiente. Si necesita información actual de internet, " +
            "usá la búsqueda web y resumí el resultado. Respondé en una o dos frases cortas.\n\n" +
            "Pedido: $text"
        return conversation.sendMessage(prompt).toString()
    }

    fun close() {
        engine?.close()
        engine = null
    }
}
