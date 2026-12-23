package com.zerr.agente

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

/**
 * Interpreta pedidos en texto con reglas fijas y los convierte en intents
 * del reloj del teléfono. No usa modelo ni internet.
 */
object Commands {

    class Result(val ok: Boolean, val message: String)

    private val reminderRe = Regex("""recordame en (\d+) (minutos?|horas?) (.+)""")
    private val timerRe = Regex("""(?:timer|temporizador)\D*(\d+)\s*(segundos?|minutos?|horas?)""")
    private val alarmRe = Regex("""alarma\D*(\d{1,2})(?::(\d{2}))?""")

    private const val LABEL = "Agente"

    fun run(context: Context, raw: String): Result {
        val text = raw.lowercase().trim()

        reminderRe.find(text)?.let { m ->
            val seconds = toSeconds(m.groupValues[1], m.groupValues[2])
            val task = m.groupValues[3]
            return launch(
                context,
                timerIntent(seconds, "Recordatorio: $task"),
                "Listo, te recuerdo en ${m.groupValues[1]} ${m.groupValues[2]}: $task."
            )
        }

        timerRe.find(text)?.let { m ->
            val seconds = toSeconds(m.groupValues[1], m.groupValues[2])
            return launch(
                context,
                timerIntent(seconds, LABEL),
                "Timer de ${m.groupValues[1]} ${m.groupValues[2]} listo."
            )
        }

        alarmRe.find(text)?.let { m ->
            val hour = m.groupValues[1].toInt()
            val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
            if (hour in 0..23 && minute in 0..59) {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, LABEL)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                return launch(context, intent, "Alarma puesta para las %02d:%02d.".format(hour, minute))
            }
        }

        return Result(
            false,
            "No entendí. Probá con: \"timer de 5 minutos\", \"alarma a las 7\" " +
                "o \"recordame en 20 minutos sacar la ropa\"."
        )
    }

    // Funciones públicas para que el modelo las use como herramientas.
    fun setTimer(context: Context, seconds: Int, label: String): String =
        launch(context, timerIntent(seconds, label), "Timer de $seconds segundos listo.").message

    fun setAlarm(context: Context, hour: Int, minute: Int): String {
        if (hour !in 0..23 || minute !in 0..59) return "Esa hora no es válida."
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, LABEL)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return launch(context, intent, "Alarma puesta para las %02d:%02d.".format(hour, minute)).message
    }

    fun setReminder(context: Context, minutes: Int, task: String): String =
        launch(
            context,
            timerIntent(minutes * 60, "Recordatorio: $task"),
            "Listo, te recuerdo en $minutes minutos: $task."
        ).message

    private fun toSeconds(amount: String, unit: String): Int {
        val n = amount.toInt()
        val factor = when {
            unit.startsWith("seg") -> 1
            unit.startsWith("hora") -> 3600
            else -> 60
        }
        return n * factor
    }

    private fun timerIntent(seconds: Int, message: String): Intent =
        Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, message)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)

    private fun launch(context: Context, intent: Intent, okMessage: String): Result =
        try {
            context.startActivity(intent)
            Result(true, okMessage)
        } catch (e: ActivityNotFoundException) {
            Result(false, "No encontré una app de reloj en el teléfono para hacer eso.")
        } catch (e: SecurityException) {
            Result(false, "El teléfono no me dejó crear eso. Revisá los permisos de la app de reloj.")
        }
}
