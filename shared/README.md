# `shared`

Módulo Kotlin/JVM compartido entre [`player-tv`](../player-tv/README.md) y [`controller-android`](../controller-android/README.md).

## Contenido

- [`Protocol.kt`](src/main/kotlin/org/screenloop/shared/Protocol.kt): constantes de protocolo mDNS (`_screenloop._tcp.`), puerto por defecto (`8765`), cabeceras de subida por fragmentos (`X-Upload-Offset`, `X-Total-Size`, `X-File-Sha256`), acciones del reproductor y utilidades de parseo de endpoints/QR.
- [`ApiModels.kt`](src/main/kotlin/org/screenloop/shared/ApiModels.kt): modelos serializables con `kotlinx.serialization` para la API REST y `playlist.json`.
