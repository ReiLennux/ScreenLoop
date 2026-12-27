<div align="center">

<img src="../docs/assets/logo-control.svg" alt="ScreenLoop Control" width="96" height="96">

# controller-android

**Aplicación de control remoto para teléfonos Android (`org.screenloop.controller`) en Kotlin nativo + Jetpack Compose.**

</div>

## Funciones

- Descubrimiento de pantallas por mDNS y respaldo UDP.
- Conexión por QR, IP manual o pantalla detectada.
- Emparejamiento por PIN de 6 dígitos con almacenamiento cifrado de tokens.
- Subida de videos MP4 por fragmentos reanudables de 4 MiB con SHA-256.
- Subida en segundo plano con WorkManager y notificación de progreso.
- Controles de reproducción `play`, `pause`, `next` y `reload`.
- Gestión de playlist: ordenar, activar o desactivar, borrar y recargar.
- Subida y eliminación de imágenes laterales para el modo ambiente.
- Interfaz adaptable a teléfonos y pantallas anchas.

## Componentes principales

- [`NsdDiscoveryManager.kt`](src/main/kotlin/org/screenloop/controller/data/NsdDiscoveryManager.kt): descubre pantallas `_screenloop._tcp.` con `NsdManager` y sondeo UDP de respaldo.
- [`ScreensScreen.kt`](src/main/kotlin/org/screenloop/controller/ui/ScreensScreen.kt): lista de pantallas guardadas y detectadas, ingreso manual de IP, escaneo de QR y emparejamiento por PIN.
- [`ScreenDetailScreen.kt`](src/main/kotlin/org/screenloop/controller/ui/ScreenDetailScreen.kt): controles de reproducción, playlist, imágenes laterales y estados de subida.
- [`TvApiClient.kt`](src/main/kotlin/org/screenloop/controller/data/TvApiClient.kt): cliente HTTP con OkHttp, autenticación Bearer y subida reanudable por fragmentos con verificación SHA-256.
- [`VideoUploadWorker.kt`](src/main/kotlin/org/screenloop/controller/upload/VideoUploadWorker.kt): ejecuta las subidas en segundo plano con notificación de progreso mediante `WorkManager`.
- [`ScreenRepository.kt`](src/main/kotlin/org/screenloop/controller/data/ScreenRepository.kt): guarda las pantallas y tokens cifrados con AES-GCM en `screens.json`.
- [`QrScannerScreen.kt`](src/main/kotlin/org/screenloop/controller/ui/QrScannerScreen.kt): escáner QR con validación del formato de URL de ScreenLoop.
- [`AboutScreen.kt`](src/main/kotlin/org/screenloop/controller/ui/AboutScreen.kt): pantalla Acerca de con versión, autor, licencia, créditos y enlaces a GitHub.

## Compilación e instalación

```bash
gradle :controller-android:test
gradle :controller-android:assembleDebug
adb install -r build/outputs/apk/debug/controller-android-debug.apk
```

La instalación completa del sistema está en [docs/instalacion-android-tv.md](../docs/instalacion-android-tv.md). La API que consume esta app está en [docs/api.md](../docs/api.md).
