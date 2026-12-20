package com.mireproductor.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Radios online gratis de todo el mundo, del catálogo libre Radio Browser
 * (radio-browser.info). No pide clave ni cuenta, y se pueden mandar a la tele.
 */
object Radios {

    private val servidores = listOf(
        "https://de1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )

    /** Sin texto: las radios argentinas más escuchadas. Con texto: busca por nombre y por género. */
    fun buscar(texto: String): List<Media> {
        val t = texto.trim()
        val q = URLEncoder.encode(t, "UTF-8")
        val base = "order=clickcount&reverse=true&hidebroken=true"
        val rutas = if (t.isEmpty()) listOf(
            "/json/stations/search?countrycode=AR&$base&limit=80",
        ) else listOf(
            "/json/stations/search?name=$q&$base&limit=60",
            "/json/stations/search?tag=$q&$base&limit=40",
        )
        val vistas = LinkedHashMap<String, Media>()
        for (ruta in rutas) {
            val arr = pedir(ruta) ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val uuid = o.optString("stationuuid")
                if (uuid.isEmpty() || uuid in vistas) continue
                aMedia(o)?.let { vistas[uuid] = it }
            }
        }
        return vistas.values.toList()
    }

    private fun pedir(ruta: String): JSONArray? {
        for (s in servidores) {
            try {
                val c = URL(s + ruta).openConnection() as HttpURLConnection
                c.connectTimeout = 6000
                c.readTimeout = 10000
                c.setRequestProperty("User-Agent", "MiReproductor/1.0")
                if (c.responseCode == 200) {
                    val txt = c.inputStream.bufferedReader().use { it.readText() }
                    c.disconnect()
                    return JSONArray(txt)
                }
                c.disconnect()
            } catch (_: Exception) {
                // Probamos con el siguiente servidor
            }
        }
        return null
    }

    private fun aMedia(o: JSONObject): Media? {
        val url = o.optString("url_resolved").ifBlank { o.optString("url") }
        if (url.isBlank() || !(url.startsWith("http://") || url.startsWith("https://"))) return null
        val nombre = arreglarTexto(o.optString("name").trim()).ifBlank { return null }
        val lugar = o.optString("state").ifBlank { o.optString("country") }
        val generos = o.optString("tags").split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(2)
        val kbps = o.optInt("bitrate", 0)
        val detalle = listOfNotNull(
            lugar.takeIf { it.isNotBlank() },
            generos.joinToString(", ").takeIf { it.isNotBlank() },
            if (kbps > 0) "$kbps kbps" else null,
        ).joinToString(" · ")
        val mime = when (o.optString("codec").uppercase()) {
            "AAC", "AAC+", "AACP", "HE-AAC" -> "audio/aac"
            "OGG", "OPUS" -> "audio/ogg"
            else -> "audio/mpeg"
        }
        val uuid = o.optString("stationuuid")
        return Media(
            id = uuid.hashCode().toLong() and 0xffffffffL,
            uri = Uri.parse(url),
            titulo = nombre,
            detalle = detalle,
            duracion = 0L,
            tam = 0L,
            mime = mime,
            esVideo = false,
            esRadio = true,
        )
    }

    // ---------- Tus radios favoritas ----------

    private const val PREFS = "mis_radios"

    fun favoritas(ctx: Context): MutableList<Media> {
        val txt = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("favoritas", "[]") ?: "[]"
        val lista = mutableListOf<Media>()
        try {
            val arr = JSONArray(txt)
            for (i in 0 until arr.length()) lista += Media.deJson(arr.getJSONObject(i))
        } catch (_: Exception) {
        }
        return lista
    }

    fun guardarFavoritas(ctx: Context, lista: List<Media>) {
        val arr = JSONArray()
        lista.forEach { arr.put(it.aJson()) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("favoritas", arr.toString()).apply()
    }
}
