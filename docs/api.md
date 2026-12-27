# Especificación de API REST (ScreenLoop TV)

El servidor corre en el reproductor Android TV (`player-tv`) en el puerto `8765` (HTTP en red local). La URL base es:

```
http://<ip-de-la-tv>:8765
```

Todos los endpoints protegidos requieren la cabecera:

```
Authorization: Bearer <token>
```

El token se obtiene al emparejar con el PIN mostrado por la TV. La comparación de tokens es en tiempo constante y cada token puede revocarse desde Ajustes de la TV o llamando a `POST /api/unpair`.

## Descubrimiento

La TV anuncia el servicio mDNS `_screenloop._tcp.` con su nombre y puerto HTTP. Como respaldo, responde a sondas UDP en el puerto `8766`:

- Sonda del cliente: texto `SCREENLOOP_DISCOVER_V1`.
- Respuesta de la TV: JSON `{ "serviceName": "<nombre>", "port": 8765 }`.

El QR mostrado en modo emparejamiento contiene una URL `http://<ipv4>:8765`.

## Formato de errores

Los errores se devuelven con el código HTTP correspondiente y un cuerpo JSON:

```json
{
  "error": "PIN incorrecto. Intentos restantes: 3",
  "code": "INVALID_PIN"
}
```

Códigos usados por el servidor: `BAD_REQUEST`, `UNAUTHORIZED`, `INVALID_PIN`, `PIN_LOCKED`, `INVALID_ID`, `INVALID_RANGE`, `OFFSET_AHEAD`, `SIZE_MISMATCH`, `CHECKSUM_MISMATCH`, `INVALID_MEDIA`, `INSUFFICIENT_STORAGE`, `WRITE_ERROR`, `UPLOAD_ERROR`, `NOT_FOUND`, `MISSING_FILE`, `INVALID_ACTION`, `INVALID_SLOT`, `SIDE_IMAGE_TOO_LARGE`, `INVALID_IMAGE`, `INTERNAL_ERROR`.

## Endpoints públicos

### `GET /api/info`

Devuelve estado general del dispositivo:

```json
{
  "deviceId": "uuid",
  "deviceName": "TV Entrada",
  "appVersion": "0.1.0",
  "freeSpaceBytes": 1234567890,
  "totalSpaceBytes": 4567890123,
  "isPlaying": true,
  "currentVideoTitle": "Promo verano",
  "playlistCount": 2,
  "uptimeSeconds": 3600
}
```

### `POST /api/pair`

Empareja un teléfono con el PIN temporal mostrado en la TV. El PIN tiene 6 dígitos, caduca a los 5 minutos y permite 5 intentos antes de un bloqueo temporal de 60 segundos. Un PIN caducado o agotado se regenera automáticamente.

Request:

```json
{
  "pin": "123456",
  "deviceName": "Pixel de Ana"
}
```

Response (`200 OK`):

```json
{
  "token": "64-hex-chars...",
  "deviceId": "uuid",
  "deviceName": "TV Entrada"
}
```

Errores:

- `401 INVALID_PIN`: PIN incorrecto; el mensaje incluye los intentos restantes.
- `429 PIN_LOCKED`: demasiados intentos; el mensaje incluye los segundos de espera.

## Endpoints protegidos

### `GET /api/videos`

Lista los videos guardados y validados en la TV:

```json
{
  "videos": [
    {
      "id": "a1b2c3d4",
      "fileName": "a1b2c3d4.mp4",
      "title": "Promo verano",
      "sizeBytes": 10485760,
      "durationMs": 30000,
      "sha256": "64-hex-chars...",
      "addedAtEpochMs": 1700000000000
    }
  ]
}
```

### `GET /api/videos/{id}/status`

Devuelve los bytes ya recibidos en disco para reanudar una subida interrumpida:

```json
{
  "videoId": "a1b2c3d4",
  "receivedBytes": 4194304,
  "totalBytes": 10485760,
  "completed": false,
  "sha256Verified": false,
  "video": null
}
```

### `PUT /api/videos/{id}`

Sube un fragmento en streaming escribiendo directo a `uploads/{id}.part`.

Cabeceras:

- `X-Upload-Offset`: byte inicial del fragmento (`0` para iniciar).
- `X-Total-Size`: tamaño total del archivo en bytes.
- `X-File-Name`: nombre original (por ejemplo `promo.mp4`), codificado en UTF-8 con porcentaje (`%HH`) para soportar emojis, acentos y espacios.
- `X-Video-Title`: título legible para la playlist, con el mismo codificado UTF-8 por porcentaje.
- `X-File-Sha256`: hash SHA-256 esperado (validado al completar `receivedBytes == totalSize`).

Respuestas:

- `202 Accepted`: fragmento recibido, subida incompleta. Devuelve un `UploadStatusResponse` con `completed: false`.
- `200 OK`: archivo completo, SHA-256 verificado y validado como video reproducible. El archivo se mueve a `videos/`, se registra en el catálogo, se añade automáticamente a `playlist.json` y se programa la extracción de colores ambientales.
- `400 INVALID_ID`, `400 INVALID_RANGE`, `409 OFFSET_AHEAD`, `400 SIZE_MISMATCH`, `422 CHECKSUM_MISMATCH`, `422 INVALID_MEDIA`, `507 INSUFFICIENT_STORAGE` o `500 WRITE_ERROR`: la subida se rechaza según el caso.

La TV reserva 64 MiB libres para estabilidad del sistema además del tamaño restante del video. Si el cliente reintenta desde un offset anterior, la TV recorta la cola sobrante para que el archivo final coincida con los bytes recibidos.

### `DELETE /api/videos/{id}`

Elimina el video de la playlist, del catálogo y del almacenamiento local.

Response (`200 OK`):

```json
{
  "deleted": "a1b2c3d4"
}
```

Si no existe responde `404 NOT_FOUND`.

### `GET /api/playlist` y `PUT /api/playlist`

Lee o reemplaza el orden y estado (`enabled`) de `playlist.json`.

Response de `GET`:

```json
{
  "version": 12,
  "items": [
    {
      "id": "a1b2",
      "file": "a1b2.mp4",
      "title": "Promo verano",
      "enabled": true
    }
  ]
}
```

`PUT` recibe:

```json
{
  "items": [
    {
      "id": "a1b2",
      "file": "a1b2.mp4",
      "title": "Promo verano",
      "enabled": true
    }
  ]
}
```

Si algún elemento referencia un archivo inexistente responde `400 MISSING_FILE`. En caso correcto devuelve el documento actualizado.

### `GET /api/side-images`

Devuelve el estado de las imágenes laterales del modo ambiente:

```json
{
  "left": {
    "configured": true,
    "sizeBytes": 123456
  },
  "right": {
    "configured": false,
    "sizeBytes": 0
  }
}
```

### `PUT /api/side-images/{slot}`

Sube una imagen lateral (`slot`: `left` o `right`) con cuerpo binario. Acepta imágenes válidas de hasta 10 MiB y responde con el estado actualizado de ambas ranuras.

Errores: `400 INVALID_SLOT`, `413 SIDE_IMAGE_TOO_LARGE`, `400 INVALID_IMAGE`.

### `DELETE /api/side-images/{slot}`

Quita la imagen lateral de la ranura indicada y responde con el estado actualizado.

### `GET /api/player/status`

Devuelve el estado del reproductor:

```json
{
  "isPlaying": true,
  "currentItemId": "a1b2",
  "currentTitle": "Promo verano",
  "positionMs": 12345,
  "durationMs": 30000,
  "lastError": null
}
```

### `POST /api/player/{action}`

Acciones soportadas: `play`, `pause`, `next`, `reload`. Devuelve el estado actualizado del reproductor. Una acción no soportada responde `400 INVALID_ACTION`.

### `POST /api/unpair`

Revoca el token del controlador que hace la petición para que la TV deje de listarlo como teléfono vinculado. Se usa al olvidar una TV desde el teléfono. Requiere Bearer token válido y responde:

```json
{
  "revoked": true
}
```
