package com.zerr.agente

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService

/** Recibe los pedidos del reloj, los procesa con el modelo y devuelve la respuesta. */
class PhoneListenerService : WearableListenerService() {

    private companion object {
        const val PATH_REQUEST = "/agente/pedido"
        const val PATH_RESPONSE = "/agente/respuesta"
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != PATH_REQUEST) return
        val pedido = String(event.data, Charsets.UTF_8)

        val llm = MainActivity.brain
        val respuesta = try {
            if (llm != null && llm.isReady()) llm.ask(pedido)
            else "El modelo todavía no está cargado en el teléfono."
        } catch (e: Exception) {
            "No pude procesar el pedido."
        }

        Wearable.getMessageClient(this).sendMessage(
            event.sourceNodeId, PATH_RESPONSE, respuesta.toByteArray(Charsets.UTF_8)
        )
    }
}
