package com.mireproductor.app

import android.content.Context
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Response
import java.io.InputStream

/**
 * Servidorcito dentro del celu. El deco Flow (Chromecast) no puede leer los
 * archivos del celu, así que la app se los sirve por el Wi-Fi de la casa.
 */
class Servidor(private val ctx: Context) : NanoHTTPD(PUERTO) {

    /** Busca un tema por su clave ("a123" o "v123"). Lo completa la pantalla principal. */
    @Volatile
    var buscar: (String) -> Media? = { null }

    /** Devuelve la imagen de fondo número N (bytes y tipo). La completa la pantalla principal. */
    @Volatile
    var fondo: (Int) -> Pair<ByteArray, String>? = { null }

    /**
     * Código secreto que cambia cada vez que se abre la app.
     * Solo el deco que recibe el link de esta app lo conoce: si otro celu o compu
     * del Wi-Fi intenta entrar, no puede ver ni descargar tus archivos.
     */
    val secreto: String = java.util.UUID.randomUUID().toString().replace("-", "")

    override fun serve(session: IHTTPSession): Response {
        val partes = session.uri.trim('/').split('/')
        if (partes.size != 2 || partes[0] != secreto) {
            return texto(Response.Status.FORBIDDEN, "Acceso no permitido")
        }
        val clave = partes[1].substringBefore('.')
        if (clave.startsWith("f")) {
            val n = clave.drop(1).toIntOrNull() ?: return texto(Response.Status.NOT_FOUND, "No encontrado")
            val (bytes, mime) = fondo(n) ?: return texto(Response.Status.NOT_FOUND, "No encontrado")
            return NanoHTTPD.newFixedLengthResponse(
                Response.Status.OK, mime, java.io.ByteArrayInputStream(bytes), bytes.size.toLong()
            ).apply { cabeceras(this) }
        }
        val m = buscar(clave) ?: return texto(Response.Status.NOT_FOUND, "No encontrado")

        val tam = m.tam
        val rango = session.headers["range"]

        return try {
            if (rango != null && rango.startsWith("bytes=") && tam > 0) {
                val partes = rango.removePrefix("bytes=").split("-")
                val desde = partes.getOrNull(0)?.toLongOrNull() ?: 0L
                val hasta = (partes.getOrNull(1)?.toLongOrNull() ?: (tam - 1)).coerceAtMost(tam - 1)
                if (desde >= tam || desde > hasta) {
                    texto(Response.Status.RANGE_NOT_SATISFIABLE, "").apply {
                        addHeader("Content-Range", "bytes */$tam")
                    }
                } else {
                    val entrada = abrir(m) ?: return texto(Response.Status.NOT_FOUND, "No se pudo abrir")
                    saltar(entrada, desde)
                    val largo = hasta - desde + 1
                    NanoHTTPD.newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, m.mime, entrada, largo).apply {
                        addHeader("Content-Range", "bytes $desde-$hasta/$tam")
                        cabeceras(this)
                    }
                }
            } else {
                val entrada = abrir(m) ?: return texto(Response.Status.NOT_FOUND, "No se pudo abrir")
                val r = if (tam > 0) NanoHTTPD.newFixedLengthResponse(Response.Status.OK, m.mime, entrada, tam)
                else NanoHTTPD.newChunkedResponse(Response.Status.OK, m.mime, entrada)
                r.apply { cabeceras(this) }
            }
        } catch (e: Exception) {
            texto(Response.Status.INTERNAL_ERROR, "Error")
        }
    }

    private fun abrir(m: Media): InputStream? = ctx.contentResolver.openInputStream(m.uri)

    private fun cabeceras(r: Response) {
        r.addHeader("Accept-Ranges", "bytes")
        r.addHeader("Access-Control-Allow-Origin", "*")
    }

    private fun texto(estado: Response.Status, msg: String): Response =
        NanoHTTPD.newFixedLengthResponse(estado, NanoHTTPD.MIME_PLAINTEXT, msg)

    private fun saltar(entrada: InputStream, cuanto: Long) {
        var falta = cuanto
        while (falta > 0) {
            val salto = entrada.skip(falta)
            if (salto > 0) {
                falta -= salto
            } else {
                if (entrada.read() == -1) break
                falta--
            }
        }
    }

    companion object {
        const val PUERTO = 8089
    }
}

/** Guarda el servidor mientras la app está viva. */
object App {
    var servidor: Servidor? = null

    fun servidor(ctx: Context): Servidor {
        servidor?.let { if (it.isAlive) return it }
        val s = Servidor(ctx.applicationContext)
        try {
            s.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        } catch (e: Exception) {
            // Puerto ocupado u otro problema: la app sigue andando en el celu igual
        }
        servidor = s
        return s
    }
}
