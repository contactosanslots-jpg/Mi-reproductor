package com.mireproductor.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

/**
 * Logo "App by Matías" que rebota por la pantalla, como el protector de pantalla del DVD.
 * Cada vez que toca un borde cambia de color.
 */
class RebotarView @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null,
) : View(ctx, attrs) {

    private val colores = intArrayOf(
        0xFFFF5A3C.toInt(), // coral
        0xFFFFD23F.toInt(), // amarillo
        0xFF4FC1C6.toInt(), // turquesa
        0xFFFF7AB6.toInt(), // rosa
        0xFF7FA8FF.toInt(), // celeste
        0xFFB8F5D0.toInt(), // verde agua
    )
    private var color = 0

    private val densidad = resources.displayMetrics.density
    private fun dp(v: Float) = v * densidad

    /** Tamaño del logo: 1 = pantalla completa, más chico para encima del video. */
    var escala = 1f
        set(v) { field = v; medir() }

    /** Transparencia (0 a 255). */
    var opacidad = 255

    var activo = false
        set(v) {
            field = v
            ultimo = 0L
            if (v) postInvalidateOnAnimation()
        }

    private val pDisco = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pSurco = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pTitulo = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val pFirma = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC) }

    private var radio = 0f
    private var anchoLogo = 0f
    private var altoLogo = 0f

    private var x = -1f
    private var y = -1f
    private var vx = 0f
    private var vy = 0f
    private var giro = 0f
    private var ultimo = 0L

    init { medir() }

    private fun medir() {
        radio = dp(34f) * escala
        pTitulo.textSize = dp(22f) * escala
        pFirma.textSize = dp(16f) * escala
        pSurco.strokeWidth = dp(1.5f) * escala
        val anchoTexto = max(pTitulo.measureText(TITULO), pFirma.measureText(FIRMA))
        anchoLogo = max(anchoTexto, radio * 2)
        altoLogo = radio * 2 + dp(10f) * escala + pTitulo.textSize + dp(4f) * escala + pFirma.textSize
        val velocidad = dp(110f) * (0.6f + 0.4f * escala) // px por segundo
        vx = if (vx < 0) -velocidad else velocidad
        vy = if (vy < 0) -velocidad * 0.8f else velocidad * 0.8f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val maxX = (width - anchoLogo).coerceAtLeast(0f)
        val maxY = (height - altoLogo).coerceAtLeast(0f)
        if (x < 0f || x > maxX) x = maxX * 0.3f
        if (y < 0f || y > maxY) y = maxY * 0.2f

        // Mover según el tiempo que pasó (así va igual de rápido en cualquier celu)
        val ahora = SystemClock.uptimeMillis()
        val dt = if (ultimo == 0L) 0f else ((ahora - ultimo).coerceAtMost(50L)) / 1000f
        ultimo = ahora
        if (activo) {
            x += vx * dt
            y += vy * dt
            giro = (giro + 90f * dt) % 360f
            var reboto = false
            if (x <= 0f) { x = 0f; vx = -vx; reboto = true }
            if (x >= maxX) { x = maxX; vx = -vx; reboto = true }
            if (y <= 0f) { y = 0f; vy = -vy; reboto = true }
            if (y >= maxY) { y = maxY; vy = -vy; reboto = true }
            if (reboto) color = (color + 1) % colores.size
        }

        val c = colores[color]
        val cx = x + anchoLogo / 2
        val cy = y + radio

        // Disco de vinilo
        pDisco.color = 0xFF0A0A0F.toInt(); pDisco.alpha = opacidad
        canvas.drawCircle(cx, cy, radio, pDisco)
        pSurco.color = 0xFF2C2C38.toInt(); pSurco.alpha = opacidad
        canvas.drawCircle(cx, cy, radio * 0.8f, pSurco)
        canvas.drawCircle(cx, cy, radio * 0.62f, pSurco)
        pDisco.color = c; pDisco.alpha = opacidad
        canvas.drawCircle(cx, cy, radio * 0.42f, pDisco)
        // Brillo que gira
        canvas.save()
        canvas.rotate(giro, cx, cy)
        pDisco.color = 0xFF12131A.toInt(); pDisco.alpha = opacidad
        canvas.drawCircle(cx + radio * 0.22f, cy, radio * 0.07f, pDisco)
        canvas.restore()
        canvas.drawCircle(cx, cy, radio * 0.08f, pDisco)

        // Textos
        var ty = y + radio * 2 + dp(10f) * escala + pTitulo.textSize * 0.85f
        pTitulo.color = 0xFFF3F1EC.toInt(); pTitulo.alpha = opacidad
        canvas.drawText(TITULO, cx - pTitulo.measureText(TITULO) / 2, ty, pTitulo)
        ty += dp(4f) * escala + pFirma.textSize
        pFirma.color = c; pFirma.alpha = opacidad
        canvas.drawText(FIRMA, cx - pFirma.measureText(FIRMA) / 2, ty, pFirma)

        if (activo) postInvalidateOnAnimation()
    }

    companion object {
        const val TITULO = "Mi Reproductor"
        const val FIRMA = "App by Matías"
    }
}
