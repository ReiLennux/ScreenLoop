# Especificación de API REST (ScreenLoop TV)

El servidor corre en la Fire TV en el puerto `8765` (HTTP en red local).
Todos los endpoints protegidos requieren la cabecera:

```
Authorization: Bearer <token>
```

## Endpoints públicos

### `GET /api/info`
Devuelve estado general del dispositivo (`deviceId`, `deviceName`, `appVersion`, `freeSpaceBytes`, `totalSpaceBytes`, `isPlaying`, `currentVideoTitle`, `playlistCount`, `uptimeSeconds`).

### `POST /api/pair`
Empareja un teléfono con el PIN temporal mostrado en la TV (máximo 5 intentos antes de bloqueo temporal).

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

## Endpoints protegidos

### `GET /api/videos`
Lista los videos guardados y validados en la TV.

### `GET /api/videos/{id}/status`
Devuelve los bytes ya recibidos en disco (`receivedBytes`) para reanudar una subida interrumpida.

### `PUT /api/videos/{id}`
Sube un fragmento en streaming escribiendo directo a `uploads/{id}.part`.

Cabeceras:
- `X-Upload-Offset`: byte inicial del fragmento (`0` para iniciar).
- `X-Total-Size`: tamaño total del archivo en bytes.
- `X-File-Name`: nombre original (ej. `promo.mp4`), codificado en UTF-8 con porcentaje (`%HH`) para soportar emojis, acentos y espacios.
- `X-Video-Title`: título legible para la playlist, con el mismo codificado UTF-8 por porcentaje.
- `X-File-Sha256`: hash SHA-256 esperado (validado al completar `receivedBytes == totalBytes`).

Al completarse el archivo, la TV verifica el SHA-256, comprueba reproducibilidad con `MediaMetadataRetriever`, mueve el archivo a `videos/` y lo agrega automáticamente a `playlist.json`.

### `DELETE /api/videos/{id}`
Elimina el video de la playlist y del almacenamiento local.

### `GET /api/playlist` / `PUT /api/playlist`
Lee o reemplaza el orden y estado (`enabled`) de `playlist.json`:

```json
{
  "version": 12,
  "items": [
    { "id": "a1b2", "file": "promo-verano.mp4", "title": "Promo verano", "enabled": true }
  ]
}
```

### `GET /api/side-images`
Devuelve el estado de las imágenes laterales del modo ambiente (`left` y `right` con `configured` y `sizeBytes`).

### `PUT /api/side-images/{slot}`
Sube una imagen lateral (`slot`: `left` o `right`) con cuerpo binario. Acepta imágenes válidas de hasta 10 MB y responde con el estado actualizado de ambas ranuras.

### `DELETE /api/side-images/{slot}`
Quita la imagen lateral de la ranura indicada y responde con el estado actualizado.

### `GET /api/player/status`
Devuelve `isPlaying`, `currentItemId`, `currentTitle`, `positionMs`, `durationMs` y `lastError`.

### `POST /api/player/{action}`
Acciones soportadas: `play`, `pause`, `next`, `reload`.

### `POST /api/unpair`
Revoca el token del controlador que hace la petición para que la TV deje de listarlo como teléfono vinculado. Se usa al olvidar una TV desde el teléfono.
