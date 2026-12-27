# Instalación en Android TV y teléfono

ScreenLoop se distribuye como dos APK separados:

- `screenloop-player-tv-debug.apk` (o `-release.apk` si hay firma): se instala en la TV.
- `screenloop-controller-android-debug.apk` (o `-release.apk` si hay firma): se instala en el teléfono.

Los archivos se publican en [GitHub Releases](https://github.com/ReiLennux/ScreenLoop/releases). Ambos dispositivos necesitan Android 7.0 o superior (API 24) y estar conectados a la misma red local.

## 1. Preparar la TV

ScreenLoop TV funciona en Android TV, Google TV y dispositivos Android con pantalla. No requiere Android TV como requisito estricto, pero la interfaz está pensada para control remoto y pantalla completa horizontal.

Antes de instalar:

1. Conecta la TV a la red por Ethernet si es posible, o a la misma red WiFi que usarás en el teléfono. Evita redes de invitados.
2. Desactiva el protector de pantalla y, si el dispositivo lo permite, las opciones de suspensión o ahorro de energía. ScreenLoop mantiene `FLAG_KEEP_SCREEN_ON`, pero algunos fabricantes aplican políticas propias por encima de la app.
3. Si vas a instalar por red o USB, activa las opciones de desarrollador y la depuración ADB en la TV. El menú varía según el fabricante; en Android TV suele estar en **Ajustes > Acerca de** pulsando varias veces sobre **Número de compilación**, y luego en **Opciones de desarrollador**.

## 2. Instalar ScreenLoop TV

### Opción A: ADB por red o USB

Es la vía más directa para desarrollo y despliegue controlado. Con la TV en la misma red:

```bash
adb connect <IP_DE_LA_TV>:5555
adb install -r screenloop-player-tv-debug.apk
```

En algunos dispositivos Android TV el emparejamiento inalámbrico requiere confirmar un código en la pantalla o usar el puerto de depuración inalámbrica. Si conectas por USB, activa la depuración USB y confirma la huella del ordenador en la TV.

### Opción B: desde la propia TV

1. Permite la instalación de aplicaciones desde fuentes desconocidas para el explorador de archivos, gestor de descargas o cliente ADB que vayas a usar. La ruta cambia según el fabricante; en Android TV suele estar en **Ajustes > Seguridad** o **Ajustes > Aplicaciones**.
2. Descarga el APK desde la página de Releases del repositorio o copia el archivo a un USB conectado a la TV.
3. Abre el archivo con el gestor de archivos o descárgalo con un navegador o gestor de descargas compatible y pulsa **Instalar**.
4. Al terminar, abre **ScreenLoop TV**.

Si el dispositivo no permite instalar APK externos, usa ADB desde otro equipo de la red.

### Opción C: compilar e instalar desde el código

Con JDK 17 y el Android SDK configurados:

```bash
gradle :player-tv:assembleDebug
adb install -r player-tv/build/outputs/apk/debug/player-tv-debug.apk
```

## 3. Instalar ScreenLoop Control en el teléfono

Instala `screenloop-controller-android-debug.apk` (o el APK de release) en el teléfono Android. Para instalar fuera de Google Play debes permitir temporalmente la instalación desde la app que abre el archivo, por ejemplo el navegador o el gestor de archivos.

Por ADB:

```bash
adb install -r screenloop-controller-android-debug.apk
```

Concede el permiso de cámara cuando lo pida el escáner QR. Si lo deniegas, puedes concederlo después en los ajustes del sistema o usar IP manual.

## 4. Primer uso y vinculación

1. Abre **ScreenLoop TV** en la pantalla. Si no hay videos activos verás una pantalla de espera neutra. El QR y el PIN no se muestran hasta activar el modo emparejamiento.
2. Pulsa **OK** o **Menú** en el control remoto de la TV para abrir **Ajustes**.
3. En la pestaña **Conexión**, pulsa **Activar emparejamiento**. La TV muestra su dirección local (`http://<ip>:8765`), un código QR y un PIN de 6 dígitos con contador de caducidad. El PIN caduca a los 5 minutos y se regenera al agotar los intentos.
4. Abre **ScreenLoop Control** en el teléfono. La TV debería aparecer en **Pantallas en la red (mDNS)**. Si no aparece, pulsa **Escanear QR** o **IP manual** e introduce la dirección mostrada en la TV.
5. Selecciona la pantalla e introduce el PIN de 6 dígitos. Al vincularse, la TV oculta el QR y el PIN y el teléfono guarda la pantalla con su token.
6. En la ficha de la pantalla pulsa **Subir video** y elige un MP4. Puedes asignar un título opcional. Espera a que termine la subida y verifica la reproducción en la TV.
7. En **Pantalla** de los ajustes de la TV puedes cambiar entre **Ajustar**, **Llenar**, **Rotar** y **Ambiente**. En **Ambiente** aparecen las opciones de imágenes laterales, escala y encaje; las imágenes se suben o eliminan desde la ficha de la pantalla en el teléfono.
8. En **Ajustes** de la TV también puedes renombrar la pantalla, revisar los teléfonos vinculados, revocar uno concreto y abrir **Modo Diagnóstico**.

## 5. Prueba de 24 horas

Antes de dejar la pantalla en producción:

- Sube al menos dos videos y comprueba que el bucle pasa de uno a otro sin quedar en negro.
- Reinicia la TV y verifica que ScreenLoop TV arranca sola y sigue reproduciendo.
- Activa el modo ambiente y comprueba los colores y las imágenes laterales.
- Pausa, reanuda, avanza y recarga desde el teléfono.
- Verifica que el teléfono detecta la TV tras reiniciar el router o cambiar de red.
- Si la TV va a estar desatendida, asigna una IP fija por DHCP y usa Ethernet.

## Formatos de video recomendados

- Contenedor MP4 con video H.264 y audio AAC.
- Resolución hasta 1080p a 30 fps para hardware modesto; 4K solo si la TV y el decodificador lo soportan de forma estable.
- Evita archivos con códecs exóticos o audio incompatible: la TV valida el archivo con `MediaMetadataRetriever` y rechaza los que no considera reproducibles.

## Desinstalación y limpieza

Al desinstalar ScreenLoop TV se eliminan también los videos, la playlist, la configuración y los tokens guardados en el almacenamiento de la app. Para conservar los ajustes entre versiones, instala actualizaciones con `adb install -r` o desde el mismo origen de firma.
