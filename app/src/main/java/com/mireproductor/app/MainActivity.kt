package com.mireproductor.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient

class MainActivity : AppCompatActivity() {

    // Vistas
    private lateinit var btnCast: MediaRouteButton
    private lateinit var cajaVideo: FrameLayout
    private lateinit var video: VideoView
    private lateinit var estado: TextView
    private lateinit var titulo: TextView
    private lateinit var tAct: TextView
    private lateinit var tTot: TextView
    private lateinit var barra: SeekBar
    private lateinit var btnPlay: Button
    private lateinit var tabMusica: Button
    private lateinit var tabVideos: Button
    private lateinit var buscar: EditText
    private lateinit var vacio: TextView
    private lateinit var lista: ListView
    private lateinit var adaptador: ArrayAdapter<Media>
    private lateinit var btnBloqueo: Button
    private lateinit var protector: FrameLayout
    private lateinit var rebotarGrande: RebotarView
    private lateinit var rebotarChico: RebotarView

    // Datos
    private var musica: List<Media> = emptyList()
    private var videos: List<Media> = emptyList()
    private var mostrados: List<Media> = emptyList()
    private var verVideos = false
    private var filtro = ""
    private var cola: List<Media> = emptyList()
    private var pos = -1

    // Reproducción
    private var player: MediaPlayer? = null
    private var castCtx: CastContext? = null
    private var sesion: CastSession? = null
    private var terminado: String? = null
    private var arrastrando = false

    // Modo bloqueo: si alguien pausa o corta desde otro lado, la app vuelve a darle play
    private var bloqueo = true
    private var quieroPausa = false
    private var esperado: String? = null
    private var ultimaPos = 0L
    private var calmaHasta = 0L // unos segundos sin "defender" después de un cambio nuestro
    private var ultimoToque = SystemClock.uptimeMillis()
    private val handler = Handler(Looper.getMainLooper())

    private val actual: Media? get() = cola.getOrNull(pos)
    private val remoto: RemoteMediaClient?
        get() = sesion?.takeIf { it.isConnected }?.remoteMediaClient
    private val transmitiendo: Boolean get() = remoto != null

    private val pedirPermisos =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            cargarBiblioteca()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        btnCast = findViewById(R.id.btnCast)
        cajaVideo = findViewById(R.id.cajaVideo)
        video = findViewById(R.id.video)
        estado = findViewById(R.id.estado)
        titulo = findViewById(R.id.titulo)
        tAct = findViewById(R.id.tAct)
        tTot = findViewById(R.id.tTot)
        barra = findViewById(R.id.barra)
        btnPlay = findViewById(R.id.btnPlay)
        tabMusica = findViewById(R.id.tabMusica)
        tabVideos = findViewById(R.id.tabVideos)
        buscar = findViewById(R.id.buscar)
        vacio = findViewById(R.id.vacio)
        lista = findViewById(R.id.lista)
        btnBloqueo = findViewById(R.id.btnBloqueo)
        protector = findViewById(R.id.protector)
        rebotarGrande = findViewById(R.id.rebotarGrande)
        rebotarChico = findViewById(R.id.rebotarChico)

        rebotarChico.escala = 0.55f
        rebotarChico.opacidad = 190
        video.keepScreenOn = true
        protector.setOnClickListener { cerrarProtector() }

        bloqueo = getPreferences(MODE_PRIVATE).getBoolean("bloqueo", true)
        pintarBloqueo()
        btnBloqueo.setOnClickListener {
            bloqueo = !bloqueo
            getPreferences(MODE_PRIVATE).edit().putBoolean("bloqueo", bloqueo).apply()
            pintarBloqueo()
            aviso(
                if (bloqueo) "Bloqueo activado: solo esta app controla la tele"
                else "Bloqueo desactivado"
            )
        }

        // Google Cast (el botón de transmitir al deco Flow)
        try {
            CastButtonFactory.setUpMediaRouteButton(applicationContext, btnCast)
            @Suppress("DEPRECATION")
            castCtx = CastContext.getSharedInstance(this)
            castCtx?.sessionManager?.addSessionManagerListener(oyenteSesion, CastSession::class.java)
        } catch (e: Exception) {
            aviso("Este celu no tiene Google Cast disponible")
        }

        // Servidor para que el deco pueda leer los archivos
        App.servidor(this).buscar = { clave ->
            val id = clave.drop(1).toLongOrNull()
            val fuente = if (clave.startsWith("v")) videos else musica
            fuente.firstOrNull { it.id == id }
        }

        adaptador = object : ArrayAdapter<Media>(this, R.layout.fila, R.id.nombre) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent)
                val m = getItem(position) ?: return v
                val esActual = actual?.let { it.clave == m.clave } == true
                v.findViewById<TextView>(R.id.nombre).apply {
                    text = m.titulo
                    setTextColor(color(if (esActual) R.color.coral else R.color.texto))
                }
                v.findViewById<TextView>(R.id.detalle).text = m.detalle
                return v
            }
        }
        lista.adapter = adaptador
        lista.setOnItemClickListener { _, _, i, _ ->
            cola = mostrados.toList()
            pos = i
            reproducir()
        }

        btnPlay.setOnClickListener { playPausa() }
        findViewById<Button>(R.id.btnSig).setOnClickListener { siguiente(false) }
        findViewById<Button>(R.id.btnAnt).setOnClickListener { anterior() }
        tabMusica.setOnClickListener { verVideos = false; refrescarLista() }
        tabVideos.setOnClickListener { verVideos = true; refrescarLista() }
        buscar.doAfterTextChanged { filtro = it?.toString().orEmpty().trim(); refrescarLista() }

        barra.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, delUsuario: Boolean) {
                if (delUsuario) tAct.text = tiempo(p.toLong())
            }
            override fun onStartTrackingTouch(s: SeekBar) { arrastrando = true }
            override fun onStopTrackingTouch(s: SeekBar) {
                arrastrando = false
                irA(s.progress.toLong())
            }
        })

        refrescarLista()
        if (tienePermisos()) cargarBiblioteca() else pedirPermisos.launch(permisos())
        handler.post(reloj)
    }

    override fun onResume() {
        super.onResume()
        // Si ya estaba transmitiendo (por ejemplo, al volver a la app), nos enganchamos
        castCtx?.sessionManager?.currentCastSession?.let { s ->
            if (s.isConnected && sesion == null) enganchar(s)
        }
        // Así aparecen las canciones que descargaste mientras la app estaba cerrada
        if (tienePermisos()) cargarBiblioteca()
    }

    override fun onDestroy() {
        handler.removeCallbacks(reloj)
        val seguirEnLaTele = transmitiendo
        soltarRemoto()
        castCtx?.sessionManager?.removeSessionManagerListener(oyenteSesion, CastSession::class.java)
        pararLocal()
        if (!seguirEnLaTele) {
            stopService(Intent(this, KeepAliveService::class.java))
            App.servidor?.stop()
            App.servidor = null
        }
        super.onDestroy()
    }

    // ---------- Biblioteca ----------

    private fun permisos(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.POST_NOTIFICATIONS,
        ) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun tienePermisos(): Boolean {
        val necesarios = if (Build.VERSION.SDK_INT >= 33)
            listOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO)
        else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        return necesarios.any {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun cargarBiblioteca() {
        Thread {
            val m = Biblioteca.cargar(this, false)
            val v = Biblioteca.cargar(this, true)
            runOnUiThread {
                musica = m
                videos = v
                refrescarLista()
            }
        }.start()
    }

    private fun refrescarLista() {
        val base = if (verVideos) videos else musica
        mostrados = if (filtro.isEmpty()) base
        else base.filter { it.titulo.contains(filtro, true) || it.detalle.contains(filtro, true) }

        adaptador.clear()
        adaptador.addAll(mostrados)

        pintarPestana(tabMusica, !verVideos)
        pintarPestana(tabVideos, verVideos)

        vacio.visibility = if (mostrados.isEmpty()) View.VISIBLE else View.GONE
        vacio.text = when {
            !tienePermisos() -> "La app necesita permiso para ver tu música y tus videos. Abrí Ajustes → Aplicaciones → Mi Reproductor → Permisos."
            base.isEmpty() && verVideos -> "No encontré videos en el celu. Cuando descargues alguno, aparece acá."
            base.isEmpty() -> "No encontré música en el celu. Cuando descargues MP3, aparecen acá."
            else -> "No hay resultados para “$filtro”."
        }
    }

    private fun pintarPestana(b: Button, activa: Boolean) {
        b.backgroundTintList = ColorStateList.valueOf(color(if (activa) R.color.texto else R.color.tarjeta))
        b.setTextColor(color(if (activa) R.color.fondo else R.color.texto))
    }

    // ---------- Reproducción ----------

    private fun reproducir(desde: Long = 0L) {
        val m = actual ?: return
        titulo.text = m.titulo
        tTot.text = tiempo(m.duracion)
        barra.max = m.duracion.toInt().coerceAtLeast(1)
        barra.progress = 0
        if (transmitiendo) transmitir(m, desde) else local(m)
        adaptador.notifyDataSetChanged()
    }

    private fun local(m: Media) {
        pararLocal()
        estado.text = "Sonando en el celu"
        if (m.esVideo) {
            cajaVideo.visibility = View.VISIBLE
            video.setVideoURI(m.uri)
            video.setOnPreparedListener { video.start(); pintarPlay() }
            video.setOnCompletionListener { siguiente(true) }
            video.setOnErrorListener { _, _, _ -> aviso("No se pudo reproducir este video"); true }
        } else {
            cajaVideo.visibility = View.GONE
            try {
                player = MediaPlayer().apply {
                    setDataSource(this@MainActivity, m.uri)
                    setOnPreparedListener { it.start(); pintarPlay() }
                    setOnCompletionListener { siguiente(true) }
                    setOnErrorListener { _, _, _ -> aviso("No se pudo reproducir este tema"); true }
                    prepareAsync()
                }
            } catch (e: Exception) {
                aviso("No se pudo abrir este tema")
            }
        }
    }

    private fun pararLocal() {
        player?.let { try { it.stop() } catch (_: Exception) {}; it.release() }
        player = null
        try { video.stopPlayback() } catch (_: Exception) {}
        cajaVideo.visibility = View.GONE
        pintarPlay()
    }

    private fun transmitir(m: Media, desde: Long) {
        val r = remoto ?: return
        pararLocal()
        val ip = ipLocal()
        if (ip == null) {
            aviso("Conectate al Wi-Fi de tu casa para transmitir")
            return
        }
        val srv = App.servidor(this)
        val url = "http://$ip:${Servidor.PUERTO}/${srv.secreto}/${m.clave}"
        esperado = url
        quieroPausa = false
        calmaHasta = SystemClock.uptimeMillis() + 4000
        ultimaPos = desde

        val datos = MediaMetadata(
            if (m.esVideo) MediaMetadata.MEDIA_TYPE_MOVIE else MediaMetadata.MEDIA_TYPE_MUSIC_TRACK
        ).apply {
            putString(MediaMetadata.KEY_TITLE, m.titulo)
            if (!m.esVideo && m.detalle.isNotEmpty()) putString(MediaMetadata.KEY_ARTIST, m.detalle)
        }
        val info = MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(m.mime)
            .setMetadata(datos)
            .build()
        r.load(
            MediaLoadRequestData.Builder()
                .setMediaInfo(info)
                .setAutoplay(true)
                .setCurrentTime(desde)
                .build()
        )
        terminado = null
        estado.text = "En la tele: " + (sesion?.castDevice?.friendlyName ?: "Flow")
        ContextCompat.startForegroundService(this, Intent(this, KeepAliveService::class.java))
    }

    private fun playPausa() {
        val r = remoto
        when {
            actual == null -> {
                if (mostrados.isEmpty()) return
                cola = mostrados.toList(); pos = 0; reproducir()
            }
            r != null -> if (r.mediaInfo == null) reproducir() else {
                quieroPausa = r.isPlaying
                r.togglePlayback()
            }
            player != null -> player?.let { if (it.isPlaying) it.pause() else it.start() }
            cajaVideo.visibility == View.VISIBLE -> if (video.isPlaying) video.pause() else video.start()
            else -> reproducir()
        }
        pintarPlay()
    }

    private fun siguiente(automatico: Boolean) {
        if (cola.isEmpty()) return
        pos++
        if (pos >= cola.size) {
            if (automatico) {
                pos = cola.size - 1
                pintarPlay()
                return
            }
            pos = 0
        }
        reproducir()
    }

    private fun anterior() {
        if (cola.isEmpty()) return
        val transcurrido = when {
            remoto != null -> remoto?.approximateStreamPosition ?: 0L
            player != null -> player?.currentPosition?.toLong() ?: 0L
            else -> video.currentPosition.toLong()
        }
        if (transcurrido > 3000) { irA(0); return }
        pos = if (pos > 0) pos - 1 else cola.size - 1
        reproducir()
    }

    private fun irA(ms: Long) {
        val r = remoto
        when {
            r != null -> r.seek(MediaSeekOptions.Builder().setPosition(ms).build())
            player != null -> player?.seekTo(ms.toInt())
            cajaVideo.visibility == View.VISIBLE -> video.seekTo(ms.toInt())
        }
    }

    private fun pintarPlay() {
        val sonando = when {
            remoto != null -> remoto?.isPlaying == true
            player != null -> try { player?.isPlaying == true } catch (_: Exception) { false }
            else -> try { video.isPlaying } catch (_: Exception) { false }
        }
        btnPlay.text = if (sonando) "⏸" else "▶"
    }

    /** Actualiza la barra de tiempo cuando suena en el celu. */
    private val reloj = object : Runnable {
        override fun run() {
            if (!transmitiendo && !arrastrando) {
                val p = when {
                    player != null -> try { player?.currentPosition ?: 0 } catch (_: Exception) { 0 }
                    cajaVideo.visibility == View.VISIBLE -> video.currentPosition
                    else -> -1
                }
                if (p >= 0) {
                    barra.progress = p
                    tAct.text = tiempo(p.toLong())
                }
            }
            revisarProtector()
            handler.postDelayed(this, 500)
        }
    }

    // ---------- Transmisión al deco ----------

    private val oyenteProgreso = RemoteMediaClient.ProgressListener { p, d ->
        if (p > 0) ultimaPos = p
        if (!arrastrando) {
            if (d > 0) {
                barra.max = d.toInt()
                tTot.text = tiempo(d)
            }
            barra.progress = p.toInt()
            tAct.text = tiempo(p)
        }
    }

    private val oyenteRemoto = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            val r = remoto ?: return
            pintarPlay()
            // Cuando termina un tema en la tele, pasa al siguiente solo
            val id = r.mediaInfo?.contentId
            if (r.playerState == MediaStatus.PLAYER_STATE_IDLE &&
                r.idleReason == MediaStatus.IDLE_REASON_FINISHED &&
                id != null && id != terminado
            ) {
                terminado = id
                siguiente(true)
                return
            }
            if (bloqueo) defender(r)
        }
    }

    /** Si alguien pausó, cortó o puso otra cosa desde otro lado, vuelve a lo nuestro. */
    private fun defender(r: RemoteMediaClient) {
        val nuestro = esperado ?: return
        val m = actual ?: return
        if (SystemClock.uptimeMillis() < calmaHasta) return
        val id = r.mediaInfo?.contentId
        when {
            // Pausaron desde otro celu, la app Google Home o el control del deco
            r.playerState == MediaStatus.PLAYER_STATE_PAUSED && !quieroPausa && id == nuestro -> {
                r.play()
            }
            // Pusieron otra cosa en la tele
            id != null && id != nuestro && r.playerState != MediaStatus.PLAYER_STATE_IDLE -> {
                calmaHasta = SystemClock.uptimeMillis() + 4000
                aviso("Alguien quiso cambiar lo que suena. Vuelvo a tu tema.")
                handler.postDelayed({ if (bloqueo && actual == m) transmitir(m, ultimaPos) }, 800)
            }
            // Cortaron la reproducción (Stop)
            r.playerState == MediaStatus.PLAYER_STATE_IDLE &&
                (r.idleReason == MediaStatus.IDLE_REASON_CANCELED ||
                    r.idleReason == MediaStatus.IDLE_REASON_INTERRUPTED) &&
                (id == null || id == nuestro) -> {
                calmaHasta = SystemClock.uptimeMillis() + 4000
                handler.postDelayed({
                    val rr = remoto ?: return@postDelayed
                    if (bloqueo && actual == m && rr.playerState == MediaStatus.PLAYER_STATE_IDLE) {
                        transmitir(m, ultimaPos)
                    }
                }, 1500)
            }
        }
    }

    private fun pintarBloqueo() {
        btnBloqueo.text = if (bloqueo) "🔒" else "🔓"
        btnBloqueo.backgroundTintList = ColorStateList.valueOf(
            color(if (bloqueo) R.color.amarillo else R.color.tarjeta)
        )
    }

    // ---------- Protector de pantalla ----------

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        ultimoToque = SystemClock.uptimeMillis()
        return super.dispatchTouchEvent(ev)
    }

    private fun abrirProtector() {
        protector.visibility = View.VISIBLE
        rebotarGrande.activo = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun cerrarProtector() {
        protector.visibility = View.GONE
        rebotarGrande.activo = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ultimoToque = SystemClock.uptimeMillis()
    }

    /** Se llama dos veces por segundo: decide cuándo mostrar el logo que rebota. */
    private fun revisarProtector() {
        val m = actual
        // Video en la tele: después de 5 segundos sin tocar el celu, aparece el protector
        val videoEnTele = transmitiendo && m?.esVideo == true && remoto?.isPlaying == true
        if (videoEnTele && protector.visibility != View.VISIBLE &&
            SystemClock.uptimeMillis() - ultimoToque > 5000
        ) abrirProtector()
        if (!videoEnTele && protector.visibility == View.VISIBLE) cerrarProtector()

        // Video en el celu: el logo rebota encima del video, más chico
        val videoEnCelu = !transmitiendo && cajaVideo.visibility == View.VISIBLE &&
            try { video.isPlaying } catch (_: Exception) { false }
        rebotarChico.visibility = if (videoEnCelu) View.VISIBLE else View.GONE
        if (rebotarChico.activo != videoEnCelu) rebotarChico.activo = videoEnCelu
    }

    private fun enganchar(s: CastSession) {
        soltarRemoto()
        sesion = s
        s.remoteMediaClient?.registerCallback(oyenteRemoto)
        s.remoteMediaClient?.addProgressListener(oyenteProgreso, 1000)
        estado.text = "Conectado a " + (s.castDevice?.friendlyName ?: "la tele")
        pintarPlay()
    }

    private fun soltarRemoto() {
        sesion?.remoteMediaClient?.let {
            it.unregisterCallback(oyenteRemoto)
            it.removeProgressListener(oyenteProgreso)
        }
        sesion = null
    }

    private val oyenteSesion = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            // Lo que sonaba en el celu sigue en la tele, desde el mismo segundo
            val desde = when {
                player != null -> try { player?.currentPosition?.toLong() ?: 0L } catch (_: Exception) { 0L }
                cajaVideo.visibility == View.VISIBLE -> video.currentPosition.toLong()
                else -> 0L
            }
            enganchar(session)
            if (actual != null) reproducir(desde)
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = enganchar(session)

        override fun onSessionEnded(session: CastSession, error: Int) {
            soltarRemoto()
            stopService(Intent(this@MainActivity, KeepAliveService::class.java))
            esperado = null
            cerrarProtector()
            estado.text = "Desconectado de la tele"
            pintarPlay()
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            aviso("No se pudo conectar con la tele. Revisá que el celu y el Flow estén en el mismo Wi-Fi.")
        }

        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
        override fun onSessionResumeFailed(session: CastSession, error: Int) {}
        override fun onSessionSuspended(session: CastSession, reason: Int) {}
    }

    // ---------- Utilidades ----------

    private fun color(id: Int): Int = ContextCompat.getColor(this, id)

    private fun aviso(texto: String) = Toast.makeText(this, texto, Toast.LENGTH_LONG).show()
}
