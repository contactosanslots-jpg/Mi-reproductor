package com.mireproductor.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import java.io.ByteArrayOutputStream

/**
 * Fondos de pantalla para la tele, al estilo Windows Media Player.
 * Se dibujan dentro de la app (no hace falta internet).
 */
object Fondos {

    /** Pares de colores de cada fondo: (arriba, abajo, brillo) */
    private val estilos = listOf(
        intArrayOf(0xFF0B1433.toInt(), 0xFF3B4FD8.toInt(), 0xFF4FC1C6.toInt()), // Noche azul
        intArrayOf(0xFF1A0B2E.toInt(), 0xFFFF5A3C.toInt(), 0xFFFFD23F.toInt()), // Atardecer
        intArrayOf(0xFF04342C.toInt(), 0xFF1D9E75.toInt(), 0xFFB8F5D0.toInt()), // Aurora
        intArrayOf(0xFF12131A.toInt(), 0xFF3C3489.toInt(), 0xFFFF7AB6.toInt()), // Neón
        intArrayOf(0xFF2C1A0B.toInt(), 0xFFBA7517.toInt(), 0xFFFAC775.toInt()), // Dorado
        intArrayOf(0xFF042C53.toInt(), 0xFF0C447C.toInt(), 0xFF85B7EB.toInt()), // Océano
    )

    val nombres = listOf("Noche azul", "Atardecer", "Aurora", "Neón", "Dorado", "Océano")
    val cantidad get() = estilos.size

    private val cache = HashMap<Int, ByteArray>()

    @Synchronized
    fun png(ctx: Context, i: Int): ByteArray {
        val n = ((i % cantidad) + cantidad) % cantidad
        cache[n]?.let { return it }
        val bytes = dibujar(ctx, n)
        cache[n] = bytes
        return bytes
    }

    private fun dibujar(ctx: Context, n: Int): ByteArray {
        val w = 1280
        val h = 720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val (arriba, abajo, brillo) = estilos[n].let { Triple(it[0], it[1], it[2]) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Degradé de fondo
        p.shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), arriba, abajo, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // Manchas de luz
        val luces = listOf(Triple(0.8f, 0.25f, 420f), Triple(0.15f, 0.85f, 360f), Triple(0.55f, 0.6f, 260f))
        for ((fx, fy, r) in luces) {
            p.shader = RadialGradient(
                w * fx, h * fy, r,
                Color.argb(110, Color.red(brillo), Color.green(brillo), Color.blue(brillo)),
                Color.TRANSPARENT, Shader.TileMode.CLAMP,
            )
            c.drawCircle(w * fx, h * fy, r, p)
        }
        p.shader = null

        // Ondas de sonido
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        for (k in 0 until 7) {
            p.color = Color.argb(40 + k * 8, 255, 255, 255)
            val base = h * 0.72f + k * 10f
            val path = android.graphics.Path()
            path.moveTo(0f, base)
            var x = 0f
            while (x <= w) {
                val y = base + (Math.sin((x / w) * Math.PI * (3 + k) + k) * (18 + k * 6)).toFloat()
                path.lineTo(x, y)
                x += 8f
            }
            c.drawPath(path, p)
        }
        p.style = Paint.Style.FILL

        // Logo del canal Encargado Digital, con esquinas redondeadas
        val logo = BitmapFactory.decodeResource(ctx.resources, R.drawable.logo_ed)
        if (logo != null) {
            val lado = 300f
            val destino = RectF(w - lado - 90f, 90f, w - 90f, 90f + lado)
            // Sombra suave detrás del logo
            p.color = Color.argb(90, 0, 0, 0)
            c.drawRoundRect(RectF(destino.left + 10f, destino.top + 14f, destino.right + 10f, destino.bottom + 14f), 48f, 48f, p)
            c.save()
            val borde = Path().apply { addRoundRect(destino, 48f, 48f, Path.Direction.CW) }
            c.clipPath(borde)
            c.drawBitmap(logo, null, destino, Paint(Paint.FILTER_BITMAP_FLAG))
            c.restore()
            logo.recycle()
        }

        // Firma
        p.color = Color.argb(220, 255, 255, 255)
        p.textSize = 30f
        p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
        val firma = "App by Matías"
        c.drawText(firma, w - p.measureText(firma) - 48f, h - 40f, p)

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }
}

/** Arregla títulos que vienen con letras rotas, por ejemplo "SÃ¡bado" -> "Sábado". */
fun arreglarTexto(s: String): String {
    if (!s.contains('Ã') && !s.contains('Â')) return s
    return try {
        val r = String(s.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
        if (r.contains('\uFFFD')) s else r
    } catch (_: Exception) {
        s
    }
}
