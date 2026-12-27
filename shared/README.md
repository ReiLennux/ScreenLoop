# `shared`

Módulo Kotlin/JVM compartido entre [`player-tv`](../player-tv/README.md) y [`controller-android`](../controller-android/README.md).

## Contenido

- [`Protocol.kt`](src/main/kotlin/org/screenloop/shared/Protocol.kt): constantes de protocolo mDNS (`_screenloop._tcp.`), puerto HTTP por defecto (`8765`), puerto UDP de descubrimiento (`8766`), cabeceras de subida por fragmentos (`X-Upload-Offset`, `X-Total-Size`, `X-File-Sha256`, `X-File-Name`, `X-Video-Title`), acciones del reproductor, codificación UTF-8 por porcentaje para cabeceras y utilidades de parseo de endpoints y QR.
- [`ApiModels.kt`](src/main/kotlin/org/screenloop/shared/ApiModels.kt): modelos serializables con `kotlinx.serialization` para la API REST, la playlist, el catálogo de videos, las imágenes laterales y los anuncios de descubrimiento.
- [`CryptoManager.kt`](src/main/kotlin/org/screenloop/shared/CryptoManager.kt): cifrado AES-GCM usado para proteger configuraciones y tokens guardados en disco.
- [`Response.kt`](src/main/kotlin/org/screenloop/shared/Response.kt): tipo de resultado usado por la capa de datos del controlador.

## Pruebas

```bash
gradle :shared:test
```
