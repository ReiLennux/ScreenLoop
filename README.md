<div align="center">

<img src="docs/assets/logo-tv.svg" alt="ScreenLoop" width="120" height="120">

# ScreenLoop

**Digital Signage open source para Android TV y Android, 100% local, sin nube y sin cuentas.**

Reproduce videos en bucle 24/7 en una TV y gestiona la pantalla desde tu teléfono por la red local.

<br>

![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white&style=flat-square)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=android&logoColor=white&style=flat-square)
![Media3](https://img.shields.io/badge/Media3-ExoPlayer-3DDC84?logo=android&logoColor=white&style=flat-square)
![Ktor](https://img.shields.io/badge/Ktor-3.1-000000?logo=ktor&logoColor=white&style=flat-square)
![Android](https://img.shields.io/badge/Android-7.0%2B-34A853?logo=android&logoColor=white&style=flat-square)
![License](https://img.shields.io/badge/License-AGPL--3.0-blue?style=flat-square)
[![Build](https://github.com/ReiLennux/ScreenLoop/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/ReiLennux/ScreenLoop/actions/workflows/build.yml)

[Descargas](https://github.com/ReiLennux/ScreenLoop/releases) · [Instalación](docs/instalacion-android-tv.md) · [Despliegue](docs/despliegue.md) · [API](docs/api.md) · [Arquitectura](docs/arquitectura.md) · [Privacidad](https://reilennux.github.io/ScreenLoop/privacidad.html)

</div>

---

## Qué es ScreenLoop

ScreenLoop convierte un Android TV o un dispositivo Android con pantalla en un cartel digital controlado desde el teléfono. La TV actúa como servidor y reproductor: guarda los videos, mantiene la lista de reproducción y expone una API HTTP en la red local. El teléfono actúa como control remoto: descubre pantallas, las vincula con un PIN, sube videos, cambia el modo de visualización y gestiona la playlist.

No requiere internet, cuentas, servidores externos ni servicios de terceros. Todo el tráfico circula entre la TV y el teléfono dentro de la misma red local.

## Características

- Reproducción en bucle 24/7 con Media3/ExoPlayer, watchdog anti-congelamiento y salto automático de archivos dañados.
- Servicio en primer plano con arranque automático al encender el dispositivo (`BOOT_COMPLETED`, `QUICKBOOT_POWERON` y actualización del paquete).
- Cuatro modos de visualización: Ajustar, Llenar, Rotar y Ambiente.
- Modo Ambiente con fondo de colores extraídos del video por segundo e imágenes laterales izquierda y derecha configurables desde el teléfono.
- Descubrimiento automático por mDNS (`_screenloop._tcp.`) con respaldo UDP en el puerto `8766`, además de IP manual y código QR.
- Emparejamiento con PIN temporal de 6 dígitos, caducidad de 5 minutos, máximo 5 intentos y bloqueo temporal tras fallos repetidos.
- Tokens Bearer revocables por dispositivo; olvidar una pantalla en el teléfono revoca el acceso en la TV.
- Subida de videos MP4 por fragmentos reanudables de 4 MB con verificación SHA-256 y validación de reproducibilidad antes de entrar en la playlist.
- Subidas en segundo plano con WorkManager y notificación de progreso.
- Playlist ordenable, activación/desactivación de elementos, borrado y controles remotos `play`, `pause`, `next` y `reload`.
- Interfaz Jetpack Compose en teléfono y TV, con navegación por D-pad en la pantalla grande y diseño adaptable en el móvil.
- Modo diagnóstico en la TV con registros en pantalla y revocación de teléfonos vinculados.
- Pantalla Acerca de con versión, autor, licencia, créditos y enlaces al repositorio en ambas apps.
- Iconos adaptativos con soporte de iconos temáticos en Android 13+.
- Distribución mediante GitHub Releases, compilación automática en Actions y firma opcional de releases.

## Arquitectura

```mermaid
flowchart LR
    subgraph Phone["Teléfono Android (controller-android)"]
        UI["Interfaz Jetpack Compose"]
        VM["ControllerViewModel"]
        Discovery["Descubrimiento mDNS / UDP / QR"]
        ApiClient["TvApiClient (OkHttp)"]
        Upload["VideoUploadWorker (WorkManager)"]
    end

    subgraph LAN["Red local (WiFi o Ethernet)"]
        DiscoveryTraffic["mDNS _screenloop._tcp.<br/>UDP 8766"]
        HttpTraffic["HTTP 8765<br/>/api/*"]
    end

    subgraph TV["Android TV (player-tv)"]
        Service["SignageService<br/>Foreground Service"]
        Server["ScreenLoopServer (Ktor CIO)"]
        Storage["MediaStorageManager<br/>videos + uploads"]
        Playlist["PlaylistRepository<br/>playlist.json"]
        Config["DeviceConfigStore<br/>device_config.json"]
        Player["PlayerController + Media3"]
        Ambient["AmbientColorExtractor<br/>ambient.json"]
        Boot["BootReceiver"]
    end

    UI --> VM
    VM --> Discovery
    VM --> ApiClient
    VM --> Upload
    Discovery <--> DiscoveryTraffic
    ApiClient <--> HttpTraffic
    Upload <--> HttpTraffic
    HttpTraffic <--> Server
    Boot --> Service
    Service --> DiscoveryTraffic
    Service --> Server
    Server --> Storage
    Server --> Playlist
    Server --> Config
    Server --> Player
    Server --> Ambient
    Playlist --> Player
    Storage --> Player
    Ambient --> Player
```

El detalle de componentes, flujos y almacenamiento está en [docs/arquitectura.md](docs/arquitectura.md).

## Módulos

- [`shared`](shared/README.md): modelos `kotlinx.serialization`, constantes del protocolo y utilidades de descubrimiento, QR y cabeceras de subida.
- [`player-tv`](player-tv/README.md): app de Android TV (`org.screenloop.player`) con reproductor, servidor Ktor, almacenamiento local y ajustes por D-pad.
- [`controller-android`](controller-android/README.md): app de control para teléfono Android (`org.screenloop.controller`) con descubrimiento, emparejamiento, subida de videos y gestión de playlist e imágenes laterales.

## Descarga e instalación

Los APK se publican en [GitHub Releases](https://github.com/ReiLennux/ScreenLoop/releases):

- `screenloop-player-tv-debug.apk`: reproductor y servidor para Android TV.
- `screenloop-controller-android-debug.apk`: control remoto para teléfono Android.
- `screenloop-player-tv-release.apk` y `screenloop-controller-android-release.apk`: solo se publican si el repositorio tiene configurados los secretos de firma.

Requisitos:

- TV: Android TV, Google TV o Android 7.0+ (API 24) con pantalla y conexión a la red local. La app declara soporte Leanback pero no lo exige, por lo que también funciona en tablets o móviles dedicados.
- Teléfono: Android 7.0+ (API 24).
- Ambos dispositivos en la misma red y subred, con el puerto TCP `8765` accesible.
- El protocolo HTTP local usa `usesCleartextTraffic`, así que no se necesita certificado ni conexión a internet.

Pasos completos para instalar sin PC, por ADB o desde un gestor de archivos en [docs/instalacion-android-tv.md](docs/instalacion-android-tv.md).

## Uso rápido

1. Instala ScreenLoop TV en la pantalla y ábrela. Sin videos muestra una pantalla de espera neutra; el QR y el PIN permanecen ocultos.
2. En la TV pulsa **OK** o **Menú** en el control remoto para abrir **Ajustes** y activa **Emparejamiento**. La pantalla muestra su dirección local, un código QR y un PIN de 6 dígitos con contador de caducidad.
3. Instala ScreenLoop Control en el teléfono y abre la app. La TV aparece por mDNS/UDP o puedes escanear el QR o ingresar la IP manualmente.
4. Introduce el PIN para vincular el teléfono. Tras el emparejamiento, el QR y el PIN se ocultan.
5. Sube un video MP4 desde el teléfono y elige un título opcional. La subida se reanuda si se interrumpe y se verifica con SHA-256.
6. En la ficha de la pantalla puedes reproducir, pausar, avanzar, recargar, ordenar la playlist, activar o desactivar videos y borrarlos.
7. En **Pantalla** (TV) cambia el modo de video a **Ambiente** y sube imágenes laterales izquierda y derecha desde el teléfono.
8. En **Ajustes** de la TV también puedes renombrar la pantalla, revocar teléfonos vinculados y abrir el **Modo Diagnóstico**.

Formatos recomendados para los videos: MP4 con H.264 y AAC, hasta 1080p a 30 fps. Se recomienda Ethernet o reserva DHCP para la TV y desactivar el protector de pantalla del sistema.

## Compilación local

Requisitos:

- JDK 17.
- Android SDK con `platforms;android-37.2` y `build-tools;36.0.0`.
- Gradle 9.6.0 (el repositorio no incluye wrapper; en CI se instala con `gradle/actions/setup-gradle`).

Comandos principales:

```bash
# Tests unitarios de todos los módulos
gradle test

# APK de depuración
gradle :player-tv:assembleDebug :controller-android:assembleDebug

# APK de release sin firmar
gradle :player-tv:assembleRelease :controller-android:assembleRelease
```

Instalación directa por ADB:

```bash
adb install -r player-tv/build/outputs/apk/debug/player-tv-debug.apk
adb install -r controller-android/build/outputs/apk/debug/controller-android-debug.apk
```

La firma de releases y el proceso completo de publicación están en [docs/despliegue.md](docs/despliegue.md).

## CI/CD y releases

El workflow [`.github/workflows/build.yml`](.github/workflows/build.yml) se ejecuta en `push` a `main` y `develop`, en tags `v*`, en Pull Requests hacia `main` o `develop` y mediante `workflow_dispatch`.

- **Ramas:** `develop` integra cambios de `feat/...` y `fix/...`; `main` recibe solo código probado desde `develop`.
- **Pull Requests:** ejecuta tests, compila ambos APK de depuración, publica una pre-release temporal `pr-<número>`, comenta los enlaces de descarga en el PR y elimina la pre-release al cerrar el PR.
- **Tags `v*`:** compila tests y APK, opcionalmente firmados si existen los secretos, genera `SHA256SUMS`, atestigua la procedencia de los APK y crea un GitHub Release con notas automáticas.
- **Artefactos:** los APK quedan disponibles como artifacts del workflow en cada ejecución.

Secretos opcionales para firmar releases:

- `SIGNING_KEYSTORE_BASE64`
- `SIGNING_KEYSTORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

## Documentación

- [Instalación en Android TV y teléfono](docs/instalacion-android-tv.md)
- [Despliegue, firma y publicación](docs/despliegue.md)
- [Arquitectura, protocolo y almacenamiento](docs/arquitectura.md)
- [Especificación de la API REST](docs/api.md)
- [Pruebas y verificación](docs/pruebas.md)
- [Solución de problemas de red](docs/solucion-problemas-red.md)
- [Guía de contribución](CONTRIBUTING.md)
- [Política de seguridad](SECURITY.md)

## Estado del proyecto

Versión actual `0.1.0`. El proyecto está en desarrollo activo y se distribuye como APK desde GitHub Releases; no hay publicación en Google Play ni dependencia de servicios en la nube.

## Contribuir

Las ideas, correcciones de documentación y Pull Requests son bienvenidos. Revisa [CONTRIBUTING.md](CONTRIBUTING.md) antes de abrir un cambio, usa las plantillas de issue para reportar errores o proponer mejoras y sigue [SECURITY.md](SECURITY.md) para vulnerabilidades.

## Tecnologías

- Kotlin y Jetpack Compose con Material 3.
- Media3/ExoPlayer para reproducción local.
- Ktor CIO para el servidor HTTP embebido.
- OkHttp, kotlinx.serialization y WorkManager en el controlador.
- Hilt para inyección de dependencias.
- ZXing para generación y escaneo de QR.
- GitHub Actions, Releases y attestations para distribución.

## Licencia

Distribuido bajo **GNU Affero General Public License v3.0**. Consulta [`LICENSE`](LICENSE). Si modificas ScreenLoop y lo ofreces como servicio en red, la licencia obliga a publicar el código fuente modificado.
