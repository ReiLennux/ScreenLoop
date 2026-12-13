# ScreenLoop

Digital Signage open source para **Fire TV** y **Android**, 100% local, sin nube y sin cuentas.

La TV actúa como servidor y reproductor 24/7. El teléfono Android actúa como control remoto para descubrir pantallas en la red local, emparejarlas con PIN, subir videos y gestionar la lista de reproducción.

---

## Arquitectura

```
Teléfono Android (controller-android)
   ├── Descubre TVs por mDNS (_screenloop._tcp.) / IP manual / QR
   ├── Empareja con PIN de 6 dígitos -> Bearer token
   └── Sube MP4 por fragmentos de 4 MB (WorkManager) y edita playlist
            │
            ▼  HTTP local (:8765)
Fire TV (player-tv)
   ├── Servidor Ktor CIO en Foreground Service
   ├── Almacenamiento local (videos + playlist.json)
   └── Media3 / ExoPlayer en bucle infinito (24/7 + watchdog)
```

## Módulos

- [`shared`](shared/README.md): modelos `kotlinx.serialization` y constantes del protocolo.
- [`player-tv`](player-tv/README.md): app reproductora y servidor HTTP para Fire TV (`org.screenloop.player`).
- [`controller-android`](controller-android/README.md): app de control remoto para teléfono Android (`org.screenloop.controller`).

## Compilación sin PC (GitHub Actions)

1. Los cambios nuevos se trabajan en ramas y se proponen mediante **Pull Request** hacia `main`.
2. El workflow [`.github/workflows/build.yml`](.github/workflows/build.yml) ejecuta `gradle test` y compila automáticamente:
   - `screenloop-player-tv-debug.apk`
   - `screenloop-controller-android-debug.apk`
3. En cada **Pull Request**, Actions publica una *pre-release* temporal `pr-<número>` y deja un comentario en el PR con los enlaces directos para probar ambos APK (en Fire TV con **Downloader** y en el teléfono) antes de aprobar el merge. Al cerrar el PR, la *pre-release* temporal se elimina automáticamente.
4. Si creas un tag (por ejemplo `v0.1.0`), GitHub Actions publica ambos APK como **Release** oficial.

## Documentación

- [Instalación en Fire TV](docs/instalacion-fire-tv.md)
- [Solución de problemas de red](docs/solucion-problemas-red.md)
- [Especificación de API REST](docs/api.md)

## Licencia

Distribuido bajo licencia **AGPL-3.0**. Consulta [`LICENSE`](LICENSE).
