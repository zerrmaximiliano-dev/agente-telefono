package com.zerr.agente

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Búsqueda web con Tavily (plan gratuito, sin tarjeta). La clave se guarda
 * cifrada con una llave del Android Keystore, desde el botón Clave.
 */
object WebSearch {
    private const val PREFS_FILE = "agente_seguro"
    private const val KEY_NAME = "tavily_key"
    private const val MAX_RESULTS = 2     // pocos resultados: se leen bien en el reloj
    private const val MAX_CHARS = 200

    private fun prefs(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREFS_FILE,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveKey(context: Context, key: String) {
        prefs(context).edit().putString(KEY_NAME, key.trim()).apply()
        // Borra la versión sin cifrar de las primeras pruebas, si existiera
        context.getSharedPreferences("agente", Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Devuelve los primeros resultados como texto corto. Bloqueante: llamar desde un hilo de fondo. */
    fun search(context: Context, query: String): String {
        val key = prefs(context).getString(KEY_NAME, null)
        if (key.isNullOrBlank()) return "No tengo clave de búsqueda. Cargala con el botón Clave."

        val conn = (URL("https://api.tavily.com/search").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
            connectTimeout = 10_000
            readTimeout = 20_000
            doOutput = true
        }
        val body = JSONObject().put("query", query).put("max_results", MAX_RESULTS).toString()
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

        if (conn.responseCode != 200) return "La búsqueda falló (código ${conn.responseCode})."
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val results = json.optJSONArray("results") ?: return "No encontré resultados."

        val sb = StringBuilder()
        for (i in 0 until minOf(MAX_RESULTS, results.length())) {
            val r = results.getJSONObject(i)
            sb.append("- ").append(r.optString("title")).append(": ")
                .append(r.optString("content").take(MAX_CHARS)).append('\n')
        }
        return if (sb.isEmpty()) "No encontré resultados." else sb.toString()
    }
}
