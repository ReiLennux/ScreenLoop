# Instalación en Fire TV (sin PC)

## 1. Preparar la Fire TV

1. En la tienda de Amazon de tu Fire TV, busca e instala la app gratuita **Downloader** (AFTVnews).
2. Ve a **Configuración > Mi Fire TV > Acerca de** y presiona 7 veces sobre el nombre del dispositivo si aún no ves **Opciones de desarrollador**.
3. Entra a **Configuración > Mi Fire TV > Opciones de desarrollador > Instalar apps desconocidas** y activa el permiso para **Downloader**.

## 2. Desactivar el protector de pantalla

Aunque ScreenLoop mantiene `FLAG_KEEP_SCREEN_ON`, conviene evitar que Fire OS apague o suspenda la TV:

- En **Configuración > Pantalla y sonido > Protector de pantalla**, selecciona **Nunca** en tiempo de inicio.
- Si usas la TV 24/7, conéctala por **Ethernet** (o asigna IP fija en el router) para mayor estabilidad.

## 3. Descargar e instalar ScreenLoop TV

1. Abre **Downloader** en la Fire TV.
2. Introduce la URL directa de `screenloop-player-tv-debug.apk` (o `-release.apk`) publicada en **GitHub Releases** de tu repositorio.
3. Pulsa **Instalar** y luego **Abrir**.

## 4. Primer uso y prueba de 24 horas

- Al iniciar sin videos, la TV muestra una pantalla neutra. El **QR** y el **PIN** permanecen ocultos.
- Para vincular un teléfono, pulsa **OK** o **Menú** en el control remoto para abrir **Ajustes** y activa el **modo emparejamiento**.
- Con el modo emparejamiento activo, la TV muestra su **IP local**, un **código QR** y un **PIN de 6 dígitos** que caduca en unos minutos.
- Abre **ScreenLoop Control** en tu teléfono, escanea el QR (o selecciona la TV detectada por mDNS) e ingresa el PIN. Tras emparejar, el QR/PIN se ocultan automáticamente.
- Sube un video MP4 (H.264 + AAC, hasta 1080p 30 fps) y verifica que reproduzca en bucle continuo.
- En **Ajustes** también puedes renombrar la TV, revocar teléfonos o abrir el **Modo Diagnóstico** (logs en pantalla).
