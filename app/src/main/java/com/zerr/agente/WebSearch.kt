package com.zerr.agente

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Búsqueda web con Tavily (plan gratuito, sin tarjeta). La clave se guarda
 * en la memoria privada de la app, desde el botón Clave.
 */
object WebSearch {
    private const val PREFS = "agente"
    private const val KEY_NAME = "tavily_key"

    fun saveKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_NAME, key.trim()).apply()
    }

    private fun getKey(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_NAME, null)

    /** Devuelve los primeros resultados como texto. Bloqueante: llamar desde un hilo de fondo. */
    fun search(context: Context, query: String): String {
        val key = getKey(context)
        if (key.isNullOrBlank()) return "No tengo clave de búsqueda. Cargala con el botón Clave."

        val conn = (URL("https://api.tavily.com/search").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
            connectTimeout = 10_000
            readTimeout = 20_000
            doOutput = true
        }
        val body = JSONObject().put("query", query).put("max_results", 3).toString()
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

        if (conn.responseCode != 200) return "La búsqueda falló (código ${conn.responseCode})."
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val results = json.optJSONArray("results") ?: return "No encontré resultados."

        val sb = StringBuilder()
        for (i in 0 until minOf(3, results.length())) {
            val r = results.getJSONObject(i)
            sb.append("- ").append(r.optString("title")).append(": ")
                .append(r.optString("content").take(300)).append('\n')
        }
        return if (sb.isEmpty()) "No encontré resultados." else sb.toString()
    }
}
