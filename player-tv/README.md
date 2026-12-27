<div align="center">

<img src="../docs/assets/logo-tv.svg" alt="ScreenLoop TV" width="96" height="96">

# player-tv

**Aplicación Android TV (`org.screenloop.player`) que reproduce videos en bucle 24/7 y expone el servidor local de gestión.**

</div>

## Funciones

- Reproducción en bucle con Media3/ExoPlayer y watchdog anti-congelamiento.
- Modos de visualización Ajustar, Llenar, Rotar y Ambiente.
- Fondo de colores ambientales extraídos del video e imágenes laterales izquierda y derecha.
- Servidor HTTP Ktor CIO en el puerto `8765` con autenticación Bearer.
- Descubrimiento por mDNS `_screenloop._tcp.` y respondedor UDP en el puerto `8766`.
- Emparejamiento por PIN de 6 dígitos con caducidad y bloqueo temporal.
- Almacenamiento local con subidas reanudables, verificación SHA-256 y validación de video.
- Servicio en primer plano y arranque automático al encender el dispositivo.
- Ajustes navegables por D-pad, revocación de teléfonos y modo diagnóstico.

## Componentes principales

- [`MainActivity.kt`](src/main/kotlin/org/screenloop/player/ui/MainActivity.kt): pantalla completa inmersiva con `FLAG_KEEP_SCREEN_ON`, `PlayerView` de Media3, pausa en `onPause`/`onStop`, liberación en `onDestroy` y pantalla de espera neutra con QR/PIN solo en modo emparejamiento.
- [`SettingsOverlay.kt`](src/main/kotlin/org/screenloop/player/ui/SettingsOverlay.kt): ajustes navegables con control remoto para activar el modo emparejamiento, ver QR/PIN con contador de caducidad, renombrar la pantalla, cambiar el modo de video, configurar imágenes laterales, revocar dispositivos y revisar logs.
- [`AboutSection.kt`](src/main/kotlin/org/screenloop/player/ui/AboutSection.kt): sección Acerca de con versión, autor, licencia, créditos y enlaces al repositorio.
- [`PlayerController.kt`](src/main/kotlin/org/screenloop/player/playback/PlayerController.kt): controla `ExoPlayer` en `REPEAT_MODE_ALL` solo mientras la UI está en primer plano, salta archivos corruptos y ejecuta un watchdog anti-congelamiento.
- [`ScreenLoopServer.kt`](src/main/kotlin/org/screenloop/player/server/ScreenLoopServer.kt): servidor HTTP embebido con Ktor CIO en el puerto `8765` con autenticación Bearer.
- [`MediaStorageManager.kt`](src/main/kotlin/org/screenloop/player/data/MediaStorageManager.kt): almacenamiento de videos, escritura por fragmentos, espacio libre, SHA-256 y validación con `MediaMetadataRetriever`.
- [`DeviceConfigStore.kt`](src/main/kotlin/org/screenloop/player/data/DeviceConfigStore.kt): identidad, nombre, PIN temporal, teléfonos vinculados, tokens cifrados, modo de video e imágenes laterales.
- [`AmbientColorExtractor.kt`](src/main/kotlin/org/screenloop/player/data/AmbientColorExtractor.kt) y [`AmbientColorRepository.kt`](src/main/kotlin/org/screenloop/player/data/AmbientColorRepository.kt): extracción y persistencia de colores ambientales en `ambient.json`.
- [`SignageService.kt`](src/main/kotlin/org/screenloop/player/service/SignageService.kt) y [`BootReceiver.kt`](src/main/kotlin/org/screenloop/player/service/BootReceiver.kt): servicio en primer plano 24/7 y arranque automático al encender la TV.

## Compilación e instalación

```bash
gradle :player-tv:test
gradle :player-tv:assembleDebug
adb install -r build/outputs/apk/debug/player-tv-debug.apk
```

La guía de instalación en TV está en [docs/instalacion-android-tv.md](../docs/instalacion-android-tv.md). La API y la arquitectura se documentan en [docs/api.md](../docs/api.md) y [docs/arquitectura.md](../docs/arquitectura.md).
