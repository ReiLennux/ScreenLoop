# `controller-android`

Aplicación de control remoto para teléfonos Android (`org.screenloop.controller`) en Kotlin nativo + Jetpack Compose.

## Funciones implementadas

- [`NsdDiscoveryManager.kt`](src/main/kotlin/org/screenloop/controller/data/NsdDiscoveryManager.kt): descubre pantallas `_screenloop._tcp.` en la red local.
- [`ScreensScreen.kt`](src/main/kotlin/org/screenloop/controller/ui/ScreensScreen.kt): lista de pantallas guardadas/detectadas, ingreso manual de IP, escaneo de QR y emparejamiento por PIN.
- [`TvApiClient.kt`](src/main/kotlin/org/screenloop/controller/data/TvApiClient.kt): cliente HTTP con OkHttp y subida por fragmentos de 4 MB reanudables con verificación SHA-256.
- [`VideoUploadWorker.kt`](src/main/kotlin/org/screenloop/controller/upload/VideoUploadWorker.kt): ejecuta las subidas en segundo plano con notificación de progreso mediante `WorkManager`.
- [`ScreenDetailScreen.kt`](src/main/kotlin/org/screenloop/controller/ui/ScreenDetailScreen.kt): control de reproducción (`play`, `pause`, `next`, `reload`), reordenamiento, activación y borrado de videos.
