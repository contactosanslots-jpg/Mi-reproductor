# Mi Reproductor

App de Android para escuchar música y ver videos descargados en el celu, y transmitirlos al deco Flow (o a cualquier Chromecast) con un toque.

## Cómo se usa

1. Abrí la app y dale permiso para ver tu música y tus videos.
2. Tocá un tema para escucharlo en el celu.
3. Tocá el botón **Transmitir** (arriba a la derecha) y elegí el Flow: lo que suena pasa a la tele.

El celu y el Flow tienen que estar en el mismo Wi-Fi. Mientras transmite, la app muestra una notificación "Transmitiendo a la tele" para no cortarse con el celu bloqueado.

- **App by Matías**: la firma aparece arriba y en el logo que rebota.
- **Protector de pantalla**: cuando un video suena en la tele y no tocás el celu por 5 segundos, el logo rebota por la pantalla. Si el video suena en el celu, rebota encima del video.
- **Bloqueo (🔒)**: si alguien pausa, corta o pone otra cosa desde otro celu o desde el control del deco, la app vuelve a poner tu tema. Además, cada vez que abrís la app se crea un código secreto, así nadie más del Wi-Fi puede abrir tus archivos.

## Cómo se arma

Cada vez que se sube un cambio a `main`, GitHub Actions compila el APK y lo publica en **Releases → ultima → MiReproductor.apk**.
