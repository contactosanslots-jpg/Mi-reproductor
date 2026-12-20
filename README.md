# Mi Reproductor

App de Android para escuchar música y ver videos descargados en el celu, y transmitirlos al deco Flow (o a cualquier Chromecast) con un toque.

## Cómo se usa

1. Abrí la app y dale permiso para ver tu música y tus videos.
2. Tocá un tema para escucharlo en el celu.
3. Tocá el botón **Transmitir** (arriba a la derecha) y elegí el Flow: lo que suena pasa a la tele.

El celu y el Flow tienen que estar en el mismo Wi-Fi. Mientras transmite, la app muestra una notificación "Transmitiendo a la tele" para no cortarse con el celu bloqueado.

## Cómo se arma

Cada vez que se sube un cambio a `main`, GitHub Actions compila el APK y lo publica en **Releases → ultima → MiReproductor.apk**.
