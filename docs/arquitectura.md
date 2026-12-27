# Arquitectura de ScreenLoop

ScreenLoop se compone de dos aplicaciones Android y un módulo Kotlin/JVM compartido. La TV aloja el servidor, el almacenamiento y el reproductor; el teléfono actúa como cliente HTTP y ejecuta las subidas en segundo plano. Toda la comunicación ocurre en la red local.

## Módulos

`shared`

- Modelos serializables con `kotlinx.serialization` para la API REST, la playlist, el catálogo de videos, las imágenes laterales y los anuncios de descubrimiento.
- Constantes del protocolo: servicio mDNS `_screenloop._tcp.`, puerto HTTP `8765`, puerto UDP `8766`, tamaño de fragmento de 4 MiB, cabeceras de subida, longitud de PIN, TTL, intentos máximos y bloqueo.
- `CryptoManager` con AES-GCM para cifrar configuraciones y tokens guardados en disco.
- Utilidades para codificar y decodificar cabeceras UTF-8 por porcentaje, parsear direcciones `host:puerto` y validar el contenido de los códigos QR.

`player-tv` (`org.screenloop.player`)

- Interfaz de pantalla completa en Compose y `PlayerView` de Media3.
- Servidor Ktor CIO embebido en un `ForegroundService`.
- Almacenamiento local de videos, catálogo, playlist, colores ambientales, imágenes laterales, configuración y logs.
- Registro mDNS, respondedor UDP de descubrimiento y receptor de arranque.

`controller-android` (`org.screenloop.controller`)

- Interfaz Compose con lista de pantallas guardadas y detectadas, escáner QR, conexión por IP manual y ficha de detalle.
- Descubrimiento con `NsdManager` y sondeo UDP de respaldo.
- Cliente OkHttp con autenticación Bearer y subida reanudable por fragmentos.
- `WorkManager` para subidas en primer plano con notificación de progreso.

## Ejecución en la TV

`SignageService` es un servicio en primer plano de tipo `mediaPlayback`. Al crearse:

1. Publica la notificación persistente del servicio.
2. Inicia `ScreenLoopServer` en `0.0.0.0:8765`.
3. Registra el servicio mDNS con el nombre actual de la pantalla.
4. Inicia el respondedor UDP en el puerto `8766`.
5. Observa cambios de nombre para volver a registrar el servicio mDNS.

`BootReceiver` inicia el servicio tras `BOOT_COMPLETED`, `QUICKBOOT_POWERON` y `MY_PACKAGE_REPLACED`. El servicio devuelve `START_STICKY` para que Android lo recree si lo detiene.

`MainActivity` mantiene la pantalla encendida con `FLAG_KEEP_SCREEN_ON`, oculta las barras del sistema y pausa la reproducción cuando pasa a segundo plano. `PlayerController` controla `ExoPlayer` en `REPEAT_MODE_ALL`, salta archivos corruptos y ejecuta un watchdog para detectar reproducciones bloqueadas. Si no hay videos activos muestra la pantalla de espera; el QR y el PIN solo se muestran cuando el usuario activa el modo emparejamiento desde Ajustes.

Los ajustes se navegan con el D-pad del control remoto e incluyen conexión, pantalla, teléfonos vinculados y diagnóstico. El modo diagnóstico muestra los registros de la aplicación y el último error de reproducción.

## Descubrimiento

La TV anuncia `_screenloop._tcp.` mediante `NsdManager`. El teléfono descubre ese servicio y resuelve su dirección y puerto. Como respaldo para redes donde mDNS falla, el controlador envía sondas UDP al puerto `8766` y la TV responde con un JSON que contiene el nombre del servicio y el puerto HTTP.

Si ambos mecanismos fallan, el usuario puede escanear el QR de la TV o escribir la IP manualmente. El QR contiene una URL `http://<ipv4>:8765`; el escáner rechaza códigos que no tengan ese formato.

## Emparejamiento y autenticación

1. El usuario activa el modo emparejamiento en la TV. Se genera un PIN aleatorio de 6 dígitos con caducidad de 5 minutos.
2. El teléfono envía `POST /api/pair` con el PIN y su nombre.
3. La TV valida el PIN. Cada fallo reduce los intentos restantes; al llegar a cero se bloquea el emparejamiento durante 60 segundos y se genera un PIN nuevo. Un PIN caducado se regenera automáticamente.
4. Si el PIN es correcto, la TV genera un token aleatorio de 32 bytes en hexadecimal, lo guarda asociado al teléfono y devuelve `token`, `deviceId` y `deviceName`.
5. El teléfono guarda la pantalla y el token en `screens.json`, cifrado con AES-GCM. La TV guarda sus clientes y tokens en `device_config.json`, también cifrado.
6. Tras el emparejamiento exitoso, la TV rota el PIN y desactiva el modo emparejamiento.

Los endpoints protegidos exigen `Authorization: Bearer <token>`. La comparación de tokens se hace en tiempo constante. La TV permite revocar un cliente por ID desde Ajustes; el teléfono puede llamar a `POST /api/unpair` al olvidar una pantalla para revocar su propio token en la TV.

## Subida de videos

Cada subida usa un identificador de video y se divide en fragmentos de hasta 4 MiB:

1. El worker consulta `GET /api/videos/{id}/status` para conocer los bytes ya recibidos en `uploads/{id}.part`.
2. Envía cada fragmento con `PUT /api/videos/{id}` indicando `X-Upload-Offset`, `X-Total-Size`, `X-File-Name`, `X-Video-Title` y `X-File-Sha256`. El servidor escribe directo en el archivo `.part` mediante acceso aleatorio.
3. Si el cliente reintenta desde un offset anterior, la TV recorta la cola sobrante para que el archivo final coincida con los bytes recibidos.
4. Antes de escribir, la TV comprueba que haya al menos 64 MiB libres además del tamaño restante. Si no hay espacio responde `507`.
5. Al alcanzar el tamaño total, la TV calcula SHA-256 y lo compara con `X-File-Sha256`. Después valida que el archivo tenga pista de video con `MediaMetadataRetriever`.
6. Si todo es válido, mueve el archivo a `videos/{id}.{ext}`, registra el video en `videos_catalog.json`, lo añade a `playlist.json` y programa la extracción de colores ambientales en segundo plano.

Los errores de rango, tamaño, checksum, formato o espacio se devuelven con códigos HTTP y un cuerpo `ApiErrorResponse`. Una subida interrumpida se reanuda desde el último fragmento confirmado.

## Reproducción y modos de visualización

`PlaylistRepository` mantiene `playlist.json` con versión, elementos, archivo, título y estado `enabled`. `PlayerController` reproduce en bucle los elementos activos y expone el estado actual a la UI y a la API.

Modos disponibles:

- `ADJUST`: muestra el video completo sin recortar, con franjas si la relación de aspecto no coincide.
- `FILL`: llena la pantalla recortando lo que sobra.
- `ROTATE`: rota el video 90 grados para contenido grabado en vertical.
- `AMBIENT`: ajusta el video y pinta un fondo con los colores ambientales extraídos del contenido, con imágenes laterales opcionales.

El modo ambiente usa `AmbientColorExtractor` para muestrear un color promedio del borde izquierdo y otro del derecho una vez por segundo, guardando la serie en `ambient.json`. Durante la reproducción interpola ambos colores según la posición actual. Las imágenes laterales izquierda y derecha se suben desde el teléfono, se validan como imágenes de hasta 10 MiB y se guardan en la carpeta de configuración de la TV. En Ajustes de la TV se controlan su escala (0.4x a 1.6x) y su encaje (Ajustar o Recortar).

## Persistencia en la TV

Los datos de la app se guardan en almacenamiento privado:

- `filesDir/config/device_config.json`: identidad, nombre, clientes vinculados, tokens, modo de video, rutas de imágenes laterales, escala y encaje. Cifrado con AES-GCM.
- `filesDir/config/side_image_0` y `side_image_1`: imágenes laterales izquierda y derecha.
- `filesDir/playlist.json`: orden y estado de la playlist.
- `filesDir/ambient.json`: series de colores ambientales por video.
- `filesDir/logs/screenloop.log`: registros y errores para diagnóstico.
- `getExternalFilesDir(null)/videos/`: archivos de video validados.
- `getExternalFilesDir(null)/uploads/{id}.part`: fragmentos de subida en curso.
- `getExternalFilesDir(null)/videos_catalog.json`: catálogo de videos con tamaño, duración, SHA-256 y fecha de alta.

Las escrituras de configuración, playlist y catálogo usan archivo temporal y renombrado para evitar corrupción ante cortes de energía.

## Persistencia y red en el teléfono

- `filesDir/screens.json`: pantallas guardadas con nombre, host, puerto, token y última conexión. Cifrado con AES-GCM; los archivos heredados en texto plano se migran al cargarse.
- El teléfono también guarda la clave de cifrado local generada por `CryptoManager` en su almacenamiento privado.
- `TvApiClient` usa OkHttp con timeouts para operaciones HTTP normales y streaming para fragmentos de subida. La app permite tráfico HTTP en claro porque el protocolo está diseñado para una red local de confianza sin certificados.

## Seguridad y alcance

El modelo de seguridad asume una red local confiable:

- El servidor escucha en todas las interfaces en el puerto `8765` sin TLS.
- El emparejamiento está desactivado por defecto y el PIN solo es visible al activar el modo emparejamiento en la TV.
- Los endpoints de gestión, playlist, imágenes laterales y reproducción requieren Bearer token.
- `/api/info` y `/api/pair` son públicos por diseño; `/api/info` expone estado básico del dispositivo.
- No hay cuentas, nube, telemetría ni conexiones salientes desde la TV.

Para despliegues en redes compartidas se recomienda aislar la TV y los teléfonos de control en una VLAN o red dedicada y no exponer el puerto `8765` a internet.
