package com.mireproductor.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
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
import com.google.android.gms.common.images.WebImage
import org.json.JSONArray
import java.net.URLEncoder

class MainActivity : AppCompatActivity() {

    // ---------- Vistas ----------
    private lateinit var btnCast: MediaRouteButton
    private lateinit var btnBloqueo: Button
    private lateinit var cajaVideo: FrameLayout
    private lateinit var video: VideoView
    private lateinit var tarjeta: LinearLayout
    private lateinit var estado: TextView
    private lateinit var titulo: TextView
    private lateinit var tAct: TextView
    private lateinit var tTot: TextView
    private lateinit var barra: SeekBar
    private lateinit var btnPlay: Button
    private lateinit var tabMusica: Button
    private lateinit var tabVideos: Button
    private lateinit var tabYoutube: Button
    private lateinit var buscar: EditText
    private lateinit var btnAgregar: Button
    private lateinit var vacio: TextView
    private lateinit var lista: ListView
    private lateinit var web: WebView
    private lateinit var pantallaCompleta: FrameLayout
    private lateinit var btnYtTele: Button
    private lateinit var adaptador: ArrayAdapter<Media>
    private lateinit var volumen: SeekBar
    private lateinit var txtVolumen: TextView
    private lateinit var audio: AudioManager

    // ---------- Datos ----------
    private var todos: MutableList<Media> = mutableListOf()
    private val musica get() = todos.filter { !it.esVideo }
    private val videos get() = todos.filter { it.esVideo }
    private var mostrados: List<Media> = emptyList()
    private var pestana = MUSICA
    private var filtro = ""
    private var cola: List<Media> = emptyList()
    private var pos = -1
    private var youtubeCargado = false

    // ---------- Reproducción ----------
    private var player: MediaPlayer? = null
    private var castCtx: CastContext? = null
    private var sesion: CastSession? = null
    private var terminado: String? = null
    private var arrastrando = false
    private val handler = Handler(Looper.getMainLooper())

    // Modo bloqueo: si alguien pausa o corta desde otro lado, la app vuelve a darle play
    private var bloqueo = true
    private var quieroPausa = false
    private var esperado: String? = null
    private var ultimaPos = 0L
    private var calmaHasta = 0L

    // Volumen
    private var moviendoVolumen = false
    private var volumenTele = -1.0 // el último volumen que elegiste para la tele (0 a 1)

    // Fondos de pantalla para la tele
    private var fondoModo = "app" // "app", "mios" o "ninguno"
    private var misFondos: MutableList<Uri> = mutableListOf()
    private var fondoSig = 0

    // Pantalla completa de YouTube
    private var vistaCompleta: View? = null
    private var avisoCompleta: WebChromeClient.CustomViewCallback? = null

    private val actual: Media? get() = cola.getOrNull(pos)
    private val remoto: RemoteMediaClient?
        get() = sesion?.takeIf { it.isConnected }?.remoteMediaClient
    private val transmitiendo: Boolean get() = remoto != null

    // ---------- Selectores de archivos ----------
    private var agregandoVideos = false
    private val elegirArchivos =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) agregar(uris, agregandoVideos)
        }
    private val elegirFondos =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isEmpty()) return@registerForActivityResult
            for (u in uris) {
                try {
                    contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {
                }
                if (u !in misFondos) misFondos.add(u)
            }
            fondoModo = "mios"
            guardarFondos()
            aviso("Listo: ${misFondos.size} foto(s) de fondo. Cambian con cada tema.")
        }
    private val pedirAvisos =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        btnCast = findViewById(R.id.btnCast)
        btnBloqueo = findViewById(R.id.btnBloqueo)
        cajaVideo = findViewById(R.id.cajaVideo)
        video = findViewById(R.id.video)
        tarjeta = findViewById(R.id.tarjeta)
        estado = findViewById(R.id.estado)
        titulo = findViewById(R.id.titulo)
        tAct = findViewById(R.id.tAct)
        tTot = findViewById(R.id.tTot)
        barra = findViewById(R.id.barra)
        btnPlay = findViewById(R.id.btnPlay)
        tabMusica = findViewById(R.id.tabMusica)
        tabVideos = findViewById(R.id.tabVideos)
        tabYoutube = findViewById(R.id.tabYoutube)
        buscar = findViewById(R.id.buscar)
        btnAgregar = findViewById(R.id.btnAgregar)
        vacio = findViewById(R.id.vacio)
        lista = findViewById(R.id.lista)
        web = findViewById(R.id.web)
        pantallaCompleta = findViewById(R.id.pantallaCompleta)
        btnYtTele = findViewById(R.id.btnYtTele)
        btnYtTele.setOnClickListener { mandarYoutubeALaTele() }
        volumen = findViewById(R.id.volumen)
        txtVolumen = findViewById(R.id.txtVolumen)
        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        volumeControlStream = AudioManager.STREAM_MUSIC

        volumen.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, delUsuario: Boolean) {
                txtVolumen.text = "$p%"
                if (delUsuario) ponerVolumen(p)
            }
            override fun onStartTrackingTouch(s: SeekBar) { moviendoVolumen = true }
            override fun onStopTrackingTouch(s: SeekBar) {
                moviendoVolumen = false
                ponerVolumen(s.progress)
            }
        })

        // Google Cast (el botón de transmitir al deco Flow)
        try {
            CastButtonFactory.setUpMediaRouteButton(applicationContext, btnCast)
            @Suppress("DEPRECATION")
            castCtx = CastContext.getSharedInstance(this)
            castCtx?.sessionManager?.addSessionManagerListener(oyenteSesion, CastSession::class.java)
        } catch (e: Exception) {
            aviso("Este celu no tiene Google Cast disponible")
        }

        // Tus listas y tus fondos
        todos = Elegidos.cargar(this)
        cargarFondos()

        // Servidor para que el deco pueda leer tus archivos y tus fondos
        val srv = App.servidor(this)
        srv.buscar = { clave ->
            val id = clave.drop(1).toLongOrNull()
            val esVideo = clave.startsWith("v")
            todos.firstOrNull { it.id == id && it.esVideo == esVideo }
        }
        srv.fondo = { n -> datosFondo(n) }

        // Bloqueo
        bloqueo = getPreferences(MODE_PRIVATE).getBoolean("bloqueo", true)
        pintarBloqueo()
        btnBloqueo.setOnClickListener {
            bloqueo = !bloqueo
            getPreferences(MODE_PRIVATE).edit().putBoolean("bloqueo", bloqueo).apply()
            pintarBloqueo()
            aviso(if (bloqueo) "Bloqueo activado: solo esta app controla la tele" else "Bloqueo desactivado")
        }

        // Botón de fondos de pantalla para la tele
        findViewById<Button>(R.id.btnFondos).apply {
            backgroundTintList = ColorStateList.valueOf(color(R.color.tarjeta))
            setOnClickListener { menuFondos() }
        }

        // Lista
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
        lista.setOnItemLongClickListener { _, _, i, _ ->
            mostrados.getOrNull(i)?.let { preguntarQuitar(it) }
            true
        }

        // Controles
        btnPlay.setOnClickListener { playPausa() }
        findViewById<Button>(R.id.btnSig).setOnClickListener { siguiente(false) }
        findViewById<Button>(R.id.btnAnt).setOnClickListener { anterior() }
        tabMusica.setOnClickListener { cambiarPestana(MUSICA) }
        tabVideos.setOnClickListener { cambiarPestana(VIDEOS) }
        tabYoutube.setOnClickListener { cambiarPestana(YOUTUBE) }
        btnAgregar.setOnClickListener {
            agregandoVideos = pestana == VIDEOS
            try {
                elegirArchivos.launch(arrayOf(if (agregandoVideos) "video/*" else "audio/*"))
            } catch (e: Exception) {
                aviso("No se pudo abrir el selector de archivos")
            }
        }

        // Buscador: filtra tu lista, o busca en YouTube en la pestaña YouTube
        buscar.doAfterTextChanged {
            if (pestana != YOUTUBE) {
                filtro = it?.toString().orEmpty().trim()
                refrescarLista()
            }
        }
        buscar.setOnEditorActionListener { _, accion, ev ->
            val enter = accion == EditorInfo.IME_ACTION_SEARCH ||
                (ev?.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN)
            if (enter && pestana == YOUTUBE) {
                buscarEnYoutube(buscar.text.toString())
                true
            } else enter
        }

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

        prepararYoutube()

        // Botón Atrás: cierra pantalla completa, vuelve atrás en YouTube, o sale
        onBackPressedDispatcher.addCallback(this) {
            when {
                vistaCompleta != null -> salirPantallaCompleta()
                pestana == YOUTUBE && web.canGoBack() -> web.goBack()
                else -> {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        }

        cambiarPestana(MUSICA)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) pedirAvisos.launch(Manifest.permission.POST_NOTIFICATIONS)
        handler.post(reloj)
    }

    override fun onResume() {
        super.onResume()
        castCtx?.sessionManager?.currentCastSession?.let { s ->
            if (s.isConnected && sesion == null) enganchar(s)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(reloj)
        val seguirEnLaTele = transmitiendo
        soltarRemoto()
        castCtx?.sessionManager?.removeSessionManagerListener(oyenteSesion, CastSession::class.java)
        pararLocal()
        web.destroy()
        if (!seguirEnLaTele) {
            stopService(Intent(this, KeepAliveService::class.java))
            App.servidor?.stop()
            App.servidor = null
        }
        super.onDestroy()
    }

    // ---------- Pestañas y lista ----------

    private fun cambiarPestana(p: Int) {
        pestana = p
        val yt = p == YOUTUBE
        pintarPestana(tabMusica, p == MUSICA)
        pintarPestana(tabVideos, p == VIDEOS)
        pintarPestana(tabYoutube, yt)

        lista.visibility = if (yt) View.GONE else View.VISIBLE
        web.visibility = if (yt) View.VISIBLE else View.GONE
        actualizarBotonYoutube()
        btnAgregar.visibility = if (yt) View.GONE else View.VISIBLE
        // En YouTube se esconde el reproductor para dejarle lugar al video
        tarjeta.visibility = if (yt) View.GONE else View.VISIBLE
        if (yt) cajaVideo.visibility = View.GONE
        else if (!transmitiendo && actual?.esVideo == true && (player == null)) cajaVideo.visibility = View.VISIBLE

        buscar.setText("")
        filtro = ""
        buscar.hint = when (p) {
            YOUTUBE -> "Buscar en YouTube…"
            VIDEOS -> "Buscar en tus videos…"
            else -> "Buscar en tu música…"
        }

        if (yt) {
            // Si sonaba algo en el celu, lo pausamos para que no se mezcle con YouTube
            if (!transmitiendo) {
                player?.let { if (it.isPlaying) it.pause() }
                if (video.isPlaying) video.pause()
                pintarPlay()
            }
            if (!youtubeCargado) {
                web.loadUrl("https://m.youtube.com")
                youtubeCargado = true
            }
            vacio.visibility = View.GONE
        } else {
            pausarYoutube()
            refrescarLista()
        }
    }

    private fun refrescarLista() {
        val base = if (pestana == VIDEOS) videos else musica
        mostrados = if (filtro.isEmpty()) base
        else base.filter { it.titulo.contains(filtro, true) || it.detalle.contains(filtro, true) }

        adaptador.clear()
        adaptador.addAll(mostrados)

        vacio.visibility = if (mostrados.isEmpty()) View.VISIBLE else View.GONE
        vacio.text = when {
            base.isEmpty() && pestana == VIDEOS ->
                "Tu lista de videos está vacía.\nTocá “+ Agregar” y elegí los videos que quieras."
            base.isEmpty() ->
                "Tu lista de música está vacía.\nTocá “+ Agregar” y elegí los temas que quieras."
            else -> "No hay resultados para “$filtro”."
        }
    }

    private fun pintarPestana(b: Button, activa: Boolean) {
        b.backgroundTintList = ColorStateList.valueOf(color(if (activa) R.color.texto else R.color.tarjeta))
        b.setTextColor(color(if (activa) R.color.fondo else R.color.texto))
    }

    private fun agregar(uris: List<Uri>, comoVideo: Boolean) {
        aviso("Agregando ${uris.size}…")
        Thread {
            val nuevos = uris.mapNotNull { u ->
                if (todos.any { it.uri == u }) null else Elegidos.desdeArchivo(this, u, comoVideo)
            }
            runOnUiThread {
                todos.addAll(nuevos)
                Elegidos.guardar(this, todos)
                refrescarLista()
                aviso(
                    when (nuevos.size) {
                        0 -> "Ya estaban en tu lista"
                        1 -> "Agregué 1 a tu lista"
                        else -> "Agregué ${nuevos.size} a tu lista"
                    }
                )
            }
        }.start()
    }

    private fun preguntarQuitar(m: Media) {
        AlertDialog.Builder(this)
            .setTitle(m.titulo)
            .setMessage("¿Lo quito de tu lista? El archivo sigue guardado en el celu.")
            .setPositiveButton("Quitar") { _, _ ->
                todos.removeAll { it.clave == m.clave }
                Elegidos.soltar(this, m)
                Elegidos.guardar(this, todos)
                refrescarLista()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- YouTube adentro de la app ----------

    @SuppressLint("SetJavaScriptEnabled")
    private fun prepararYoutube() {
        web.setBackgroundColor(color(R.color.fondo))
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
        }
        web.webViewClient = object : WebViewClient() {
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                actualizarBotonYoutube()
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                actualizarBotonYoutube()
            }

            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val u = req.url
                val host = u.host.orEmpty()
                val esYoutube = (u.scheme == "https" || u.scheme == "http") && (
                    host.endsWith("youtube.com") || host.endsWith("youtu.be") ||
                        host.endsWith("google.com") || host.endsWith("gstatic.com") ||
                        host.endsWith("googlevideo.com") || host.endsWith("ytimg.com")
                    )
                // Todo lo que no sea YouTube (o links para abrir otras apps) queda bloqueado
                return !esYoutube
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (vistaCompleta != null) { callback.onCustomViewHidden(); return }
                vistaCompleta = view
                avisoCompleta = callback
                pantallaCompleta.addView(view, FrameLayout.LayoutParams(-1, -1))
                pantallaCompleta.visibility = View.VISIBLE
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }

            override fun onHideCustomView() = salirPantallaCompleta()
        }
    }

    private fun salirPantallaCompleta() {
        vistaCompleta?.let { pantallaCompleta.removeView(it) }
        vistaCompleta = null
        pantallaCompleta.visibility = View.GONE
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        avisoCompleta?.onCustomViewHidden()
        avisoCompleta = null
    }

    private fun buscarEnYoutube(texto: String) {
        val q = texto.trim()
        if (q.isEmpty()) return
        web.loadUrl("https://m.youtube.com/results?search_query=" + URLEncoder.encode(q, "UTF-8"))
        youtubeCargado = true
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(buscar.windowToken, 0)
        buscar.clearFocus()
    }

    /** Saca el código del video de la página de YouTube que estás viendo. */
    private fun idVideoYoutube(): String? {
        val u = Uri.parse(web.url ?: return null)
        u.getQueryParameter("v")?.takeIf { it.isNotBlank() }?.let { return it }
        val partes = u.pathSegments
        val i = partes.indexOf("shorts")
        if (i >= 0 && i + 1 < partes.size) return partes[i + 1]
        return null
    }

    private fun actualizarBotonYoutube() {
        btnYtTele.visibility =
            if (pestana == YOUTUBE && idVideoYoutube() != null) View.VISIBLE else View.GONE
    }

    /**
     * YouTube no deja que otras apps manden sus videos a la tele,
     * así que lo pasamos a la app de YouTube (desde el mismo segundo) y ella lo transmite.
     */
    private fun mandarYoutubeALaTele() {
        val id = idVideoYoutube() ?: return
        web.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(!v)return 0;v.pause();return Math.floor(v.currentTime);})()"
        ) { r ->
            val seg = r?.trim('"')?.toDoubleOrNull()?.toInt() ?: 0
            val link = "https://www.youtube.com/watch?v=$id" + if (seg > 0) "&t=${seg}s" else ""
            val abrir = Intent(Intent.ACTION_VIEW, Uri.parse(link))
            try {
                startActivity(Intent(abrir).setPackage("com.google.android.youtube"))
                aviso("Si no arranca en la tele, tocá el botón de transmitir en YouTube y elegí el Flow")
            } catch (_: Exception) {
                try { startActivity(abrir) } catch (_: Exception) { aviso("Instalá la app de YouTube para mandarlo a la tele") }
            }
        }
    }

    private fun pausarYoutube() {
        if (!youtubeCargado) return
        web.evaluateJavascript(
            "document.querySelectorAll('video').forEach(function(v){v.pause()})", null
        )
    }

    // ---------- Fondos de pantalla para la tele ----------

    private fun cargarFondos() {
        val p = getPreferences(MODE_PRIVATE)
        fondoModo = p.getString("fondoModo", "app") ?: "app"
        misFondos = mutableListOf()
        try {
            val arr = JSONArray(p.getString("misFondos", "[]"))
            for (i in 0 until arr.length()) misFondos.add(Uri.parse(arr.getString(i)))
        } catch (_: Exception) {
        }
        if (fondoModo == "mios" && misFondos.isEmpty()) fondoModo = "app"
    }

    private fun guardarFondos() {
        val arr = JSONArray()
        misFondos.forEach { arr.put(it.toString()) }
        getPreferences(MODE_PRIVATE).edit()
            .putString("fondoModo", fondoModo)
            .putString("misFondos", arr.toString())
            .apply()
    }

    private fun menuFondos() {
        val opciones = arrayOf(
            "Fondos de Mi Reproductor" + if (fondoModo == "app") "  ✓" else "",
            "Mis fotos" + if (fondoModo == "mios") "  ✓ (${misFondos.size})" else "",
            "Agregar fotos de fondo…",
            "Borrar mis fotos de fondo",
            "Sin fondo" + if (fondoModo == "ninguno") "  ✓" else "",
        )
        AlertDialog.Builder(this)
            .setTitle("Fondo en la tele mientras suena la música")
            .setItems(opciones) { _, i ->
                when (i) {
                    0 -> { fondoModo = "app"; guardarFondos(); aviso("Fondos de Mi Reproductor: cambian con cada tema") }
                    1 -> if (misFondos.isEmpty()) {
                        aviso("Primero agregá fotos de fondo")
                    } else {
                        fondoModo = "mios"; guardarFondos(); aviso("Usando tus fotos de fondo")
                    }
                    2 -> try { elegirFondos.launch(arrayOf("image/*")) } catch (_: Exception) { aviso("No se pudo abrir la galería") }
                    3 -> {
                        misFondos.forEach {
                            try { contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
                        }
                        misFondos.clear()
                        if (fondoModo == "mios") fondoModo = "app"
                        guardarFondos()
                        aviso("Borré tus fotos de fondo de la app")
                    }
                    4 -> { fondoModo = "ninguno"; guardarFondos(); aviso("Sin fondo en la tele") }
                }
            }
            .show()
    }

    private fun cantidadFondos(): Int = when (fondoModo) {
        "mios" -> misFondos.size
        "app" -> Fondos.cantidad
        else -> 0
    }

    /** Lo que el servidor le entrega a la tele cuando pide el fondo número n. */
    private fun datosFondo(n: Int): Pair<ByteArray, String>? {
        return try {
            if (fondoModo == "mios" && misFondos.isNotEmpty()) {
                val u = misFondos[n % misFondos.size]
                val bytes = contentResolver.openInputStream(u)?.use { it.readBytes() } ?: return null
                bytes to (contentResolver.getType(u) ?: "image/jpeg")
            } else {
                Fondos.png(this, n) to "image/png"
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---------- Reproducción ----------

    private fun reproducir(desde: Long = 0L) {
        val m = actual ?: return
        titulo.text = m.titulo
        tTot.text = tiempo(m.duracion)
        barra.max = m.duracion.toInt().coerceAtLeast(1)
        barra.progress = 0
        pausarYoutube()
        if (transmitiendo) transmitir(m, desde) else local(m)
        adaptador.notifyDataSetChanged()
    }

    private fun local(m: Media) {
        pararLocal()
        estado.text = "Sonando en el celu"
        if (m.esVideo) {
            cajaVideo.visibility = View.VISIBLE
            video.keepScreenOn = true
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
                aviso("No se pudo abrir este tema. ¿Lo borraste o lo moviste?")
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
        val base = "http://$ip:${Servidor.PUERTO}/${srv.secreto}/"
        val url = base + m.clave
        esperado = url
        quieroPausa = false
        ultimaPos = desde
        calmaHasta = SystemClock.uptimeMillis() + 4000

        val datos = MediaMetadata(
            if (m.esVideo) MediaMetadata.MEDIA_TYPE_MOVIE else MediaMetadata.MEDIA_TYPE_MUSIC_TRACK
        ).apply {
            putString(MediaMetadata.KEY_TITLE, m.titulo)
            if (!m.esVideo) {
                if (m.detalle.isNotEmpty()) putString(MediaMetadata.KEY_ARTIST, m.detalle)
                putString(MediaMetadata.KEY_ALBUM_TITLE, "App by Matías")
                // Fondo de pantalla: uno distinto con cada tema
                val n = cantidadFondos()
                if (n > 0) {
                    val img = Uri.parse(base + "f" + (fondoSig % n))
                    fondoSig++
                    addImage(WebImage(img, 1280, 720))
                    addImage(WebImage(img, 1280, 720))
                }
            }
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
            leerVolumen()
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
            r.playerState == MediaStatus.PLAYER_STATE_PAUSED && !quieroPausa && id == nuestro -> {
                r.play()
            }
            id != null && id != nuestro && r.playerState != MediaStatus.PLAYER_STATE_IDLE -> {
                calmaHasta = SystemClock.uptimeMillis() + 4000
                aviso("Alguien quiso cambiar lo que suena. Vuelvo a tu tema.")
                handler.postDelayed({ if (bloqueo && actual == m) transmitir(m, ultimaPos) }, 800)
            }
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

    // ---------- Volumen ----------

    /** p va de 0 a 100. Si transmitís, cambia el volumen de la tele; si no, el del celu. */
    private fun ponerVolumen(p: Int) {
        val s = sesion?.takeIf { it.isConnected }
        if (s != null) {
            volumenTele = p / 100.0
            try { s.volume = volumenTele } catch (_: Exception) {}
        } else {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(p * max / 100f), 0)
        }
    }

    /** Mueve la barra si el volumen cambió por otro lado. Con el bloqueo, la tele vuelve a tu volumen. */
    private fun leerVolumen() {
        if (moviendoVolumen) return
        val s = sesion?.takeIf { it.isConnected }
        val p = if (s != null) {
            val v = try { s.volume } catch (_: Exception) { 0.0 }
            if (bloqueo && volumenTele >= 0 && Math.abs(v - volumenTele) > 0.02) {
                try { s.volume = volumenTele } catch (_: Exception) {}
                (volumenTele * 100).toInt()
            } else (v * 100).toInt()
        } else {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
        }
        if (volumen.progress != p) volumen.progress = p
        txtVolumen.text = "$p%"
    }

    /** Los botones de volumen del celu manejan la tele mientras transmitís. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val s = sesion?.takeIf { it.isConnected }
        if (s != null && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            val actualVol = try { s.volume } catch (_: Exception) { 0.5 }
            val paso = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 0.05 else -0.05
            volumenTele = (actualVol + paso).coerceIn(0.0, 1.0)
            try { s.volume = volumenTele } catch (_: Exception) {}
            val p = (volumenTele * 100).toInt()
            volumen.progress = p
            txtVolumen.text = "$p%"
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun pintarBloqueo() {
        btnBloqueo.text = if (bloqueo) "🔒" else "🔓"
        btnBloqueo.backgroundTintList = ColorStateList.valueOf(
            color(if (bloqueo) R.color.amarillo else R.color.tarjeta)
        )
    }

    private fun enganchar(s: CastSession) {
        soltarRemoto()
        sesion = s
        s.remoteMediaClient?.registerCallback(oyenteRemoto)
        s.remoteMediaClient?.addProgressListener(oyenteProgreso, 1000)
        volumenTele = try { s.volume } catch (_: Exception) { -1.0 }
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
            esperado = null
            volumenTele = -1.0
            stopService(Intent(this@MainActivity, KeepAliveService::class.java))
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

    companion object {
        const val MUSICA = 0
        const val VIDEOS = 1
        const val YOUTUBE = 2
    }
}
