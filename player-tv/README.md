# `player-tv`

Aplicación Android TV / Fire TV (`org.screenloop.player`) encargada de reproducir videos en bucle 24/7 y exponer el servidor local de gestión.

## Componentes principales

- [`MainActivity.kt`](src/main/kotlin/org/screenloop/player/ui/MainActivity.kt): pantalla completa inmersiva con `FLAG_KEEP_SCREEN_ON`, `PlayerView` de Media3, pausa en `onPause`/`onStop`, liberación en `onDestroy` y pantalla de espera neutra (QR/PIN solo en modo emparejamiento).
- [`SettingsOverlay.kt`](src/main/kotlin/org/screenloop/player/ui/SettingsOverlay.kt): ajustes navegables con control remoto (D-pad) para activar el modo emparejamiento y ver QR/PIN con contador de caducidad, renombrar pantalla, revocar dispositivos y revisar logs del modo diagnóstico.
- [`PlayerController.kt`](src/main/kotlin/org/screenloop/player/playback/PlayerController.kt): controla `ExoPlayer` en `REPEAT_MODE_ALL` solo mientras la UI está en primer plano, salta archivos corruptos sin quedar en negro y ejecuta un watchdog anti-congelamiento.
- [`ScreenLoopServer.kt`](src/main/kotlin/org/screenloop/player/server/ScreenLoopServer.kt): servidor HTTP embebido con Ktor CIO en el puerto `8765` con autenticación Bearer.
- [`SignageService.kt`](src/main/kotlin/org/screenloop/player/service/SignageService.kt) y [`BootReceiver.kt`](src/main/kotlin/org/screenloop/player/service/BootReceiver.kt): servicio en primer plano 24/7 y arranque automático al encender la TV.
