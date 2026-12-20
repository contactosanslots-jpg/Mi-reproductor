package com.mireproductor.app

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.net.Inet4Address
import java.net.NetworkInterface

/** Un tema o video guardado en el celu. */
data class Media(
    val id: Long,
    val uri: Uri,
    val titulo: String,
    val detalle: String,
    val duracion: Long,
    val tam: Long,
    val mime: String,
    val esVideo: Boolean,
) {
    /** Clave que usa el servidor: "a123" para música, "v123" para video. */
    val clave: String get() = (if (esVideo) "v" else "a") + id
}

object Biblioteca {

    /** Lee la música o los videos que hay en el celu, lo más nuevo primero. */
    fun cargar(ctx: Context, video: Boolean): List<Media> {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val columnas = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.TITLE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            "duration",
        )
        if (!video) columnas += MediaStore.Audio.AudioColumns.ARTIST

        // Música: más de 30 segundos (así no aparecen ringtones ni audios de WhatsApp cortos)
        val minimo = if (video) "1000" else "30000"
        val lista = mutableListOf<Media>()
        try {
            ctx.contentResolver.query(
                base,
                columnas.toTypedArray(),
                "duration >= ?",
                arrayOf(minimo),
                MediaStore.MediaColumns.DATE_ADDED + " DESC",
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val iTit = c.getColumnIndexOrThrow(MediaStore.MediaColumns.TITLE)
                val iNom = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val iTam = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val iMime = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val iDur = c.getColumnIndexOrThrow("duration")
                val iArt = if (video) -1 else c.getColumnIndex(MediaStore.Audio.AudioColumns.ARTIST)

                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val titulo = c.getString(iTit)?.takeIf { it.isNotBlank() }
                        ?: c.getString(iNom)?.substringBeforeLast('.')
                        ?: "Sin nombre"
                    val dur = c.getLong(iDur)
                    val artista = if (iArt >= 0) c.getString(iArt) else null
                    val detalle = listOfNotNull(
                        artista?.takeIf { it.isNotBlank() && it != "<unknown>" },
                        tiempo(dur),
                    ).joinToString(" · ")
                    val mime = c.getString(iMime) ?: if (video) "video/mp4" else "audio/mpeg"
                    lista += Media(
                        id = id,
                        uri = ContentUris.withAppendedId(base, id),
                        titulo = titulo,
                        detalle = detalle,
                        duracion = dur,
                        tam = c.getLong(iTam),
                        mime = mime,
                        esVideo = video,
                    )
                }
            }
        } catch (e: Exception) {
            // Sin permiso o sin almacenamiento: devolvemos la lista vacía
        }
        return lista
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
