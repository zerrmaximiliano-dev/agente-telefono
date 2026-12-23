package com.zerr.agente

import android.content.Context
import com.google.ai.edge.litertlm.*

/**
 * Herramientas que el modelo puede elegir. LiteRT-LM lee las anotaciones,
 * arma el esquema y ejecuta la función cuando el modelo la pide.
 */
class AgentTools(private val context: Context) : ToolSet {

    @Tool(description = "Pone un temporizador (cuenta regresiva) en el reloj del teléfono.")
    fun setTimer(
        @ToolParam(description = "Duración en segundos") seconds: Int,
        @ToolParam(description = "Nombre corto del temporizador") label: String
    ): String = Commands.setTimer(context, seconds, label)

    @Tool(description = "Pone una alarma a una hora del día.")
    fun setAlarm(
        @ToolParam(description = "Hora, de 0 a 23") hour: Int,
        @ToolParam(description = "Minutos, de 0 a 59") minute: Int
    ): String = Commands.setAlarm(context, hour, minute)

    @Tool(description = "Crea un recordatorio que suena dentro de una cantidad de minutos.")
    fun setReminder(
        @ToolParam(description = "Minutos hasta el recordatorio") minutes: Int,
        @ToolParam(description = "Texto del recordatorio") task: String
    ): String = Commands.setReminder(context, minutes, task)
}
