package com.mireproductor.app

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface

/** Un tema o video que agregaste a tu lista. */
data class Media(
    val id: Long,
    val uri: Uri,
    val titulo: String,
    val detalle: String,
    val duracion: Long,
    val tam: Long,
    val mime: String,
    val esVideo: Boolean,
    val esRadio: Boolean = false,
) {
    /** Clave que usa el servidor: "a123" para música, "v123" para video, "r123" para radios. */
    val clave: String get() = (if (esRadio) "r" else if (esVideo) "v" else "a") + id

    fun aJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("uri", uri.toString())
        .put("titulo", titulo)
        .put("detalle", detalle)
        .put("duracion", duracion)
        .put("tam", tam)
        .put("mime", mime)
        .put("video", esVideo)
        .put("radio", esRadio)

    companion object {
        fun deJson(o: JSONObject) = Media(
            id = o.getLong("id"),
            uri = Uri.parse(o.getString("uri")),
            titulo = o.optString("titulo", "Sin nombre"),
            detalle = o.optString("detalle", ""),
            duracion = o.optLong("duracion", 0L),
            tam = o.optLong("tam", 0L),
            mime = o.optString("mime", "audio/mpeg"),
            esVideo = o.optBoolean("video", false),
            esRadio = o.optBoolean("radio", false),
        )
    }
}

/**
 * Tus listas: solo lo que vos elegís con "+ Agregar".
 * Se guardan en el celu, así siguen ahí la próxima vez que abrís la app.
 */
object Elegidos {
    private const val PREFS = "mis_listas"

    fun cargar(ctx: Context): MutableList<Media> {
        val txt = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lista", "[]") ?: "[]"
        val lista = mutableListOf<Media>()
        try {
            val arr = JSONArray(txt)
            for (i in 0 until arr.length()) lista += Media.deJson(arr.getJSONObject(i))
        } catch (_: Exception) {
        }
        return lista
    }

    fun guardar(ctx: Context, lista: List<Media>) {
        val arr = JSONArray()
        lista.forEach { arr.put(it.aJson()) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("lista", arr.toString()).apply()
    }

    private fun nuevoId(ctx: Context): Long {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = p.getLong("proximo", 1L)
        p.edit().putLong("proximo", id + 1).apply()
        return id
    }

    /** Arma un Media a partir de un archivo que elegiste. Tarda un poco: llamarlo fuera de la pantalla. */
    fun desdeArchivo(ctx: Context, uri: Uri, video: Boolean): Media? {
        val cr = ctx.contentResolver
        try {
            cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
        var nombre: String? = null
        var tam = 0L
        try {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    nombre = c.getString(0)
                    tam = if (c.isNull(1)) 0L else c.getLong(1)
                }
            }
        } catch (_: Exception) {
            return null
        }
        var duracion = 0L
        var artista: String? = null
        var tituloMeta: String? = null
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(ctx, uri)
            duracion = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            artista = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            tituloMeta = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
        } catch (_: Exception) {
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }
        val titulo = arreglarTexto(
            tituloMeta?.takeIf { it.isNotBlank() }
                ?: nombre?.substringBeforeLast('.')
                ?: "Sin nombre"
        )
        artista = artista?.let { arreglarTexto(it) }
        val detalle = listOfNotNull(
            artista?.takeIf { it.isNotBlank() && it != "<unknown>" },
            if (duracion > 0) tiempo(duracion) else null,
        ).joinToString(" · ")
        val mime = cr.getType(uri) ?: if (video) "video/mp4" else "audio/mpeg"
        return Media(nuevoId(ctx), uri, titulo, detalle, duracion, tam, mime, video)
    }

    fun soltar(ctx: Context, m: Media) {
        try {
            ctx.contentResolver.releasePersistableUriPermission(m.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
    }
}

/** 185000 -> "3:05" */
fun tiempo(ms: Long): String {
    if (ms <= 0) return "0:00"
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val seg = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, seg) else "%d:%02d".format(m, seg)
}

/** Dirección del celu dentro del Wi-Fi de la casa (por ejemplo 192.168.0.23). */
fun ipLocal(): String? {
    return try {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
        for (ni in interfaces) {
            for (dir in ni.inetAddresses.toList()) {
                if (dir is Inet4Address && dir.isSiteLocalAddress) return dir.hostAddress
            }
        }
        null
    } catch (e: Exception) {
        null
    }
}
