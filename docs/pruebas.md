# 🧪 Pruebas de ScreenLoop

<div align="center">

[![Gradle](https://img.shields.io/badge/Gradle-9.6.0-02303A?style=flat-square&logo=gradle&logoColor=white)](https://gradle.org)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![JUnit](https://img.shields.io/badge/JUnit-Pruebas_JVM-25A162?style=flat-square)](https://junit.org)

</div>

ScreenLoop incluye pruebas unitarias JVM en los tres módulos (`shared`, `player-tv` y `controller-android`). Las pruebas se ejecutan con Gradle y no necesitan dispositivos ni conexión a internet.

## ▶️ Ejecución

```bash
# Todos los módulos
gradle test

# Un módulo concreto
gradle :shared:test
gradle :player-tv:test
gradle :controller-android:test

# Una clase concreta
gradle :player-tv:test --tests "org.screenloop.player.data.PlaylistAndStorageTest"
```

Requisitos: JDK 17, Gradle 9.6.0 y Android SDK con `platforms;android-37.2` y `build-tools;36.0.0`.

## 🧩 Cobertura actual

### `shared`

| Archivo | Qué comprueba |
| --- | --- |
| `ApiModelsTest` | Serialización y deserialización de la playlist, cabeceras codificadas por porcentaje, parseo de endpoints, anuncios UDP y respuestas de imágenes laterales |
| `CryptoManagerTest` | Cifrado y descifrado AES-GCM, IV aleatorio por operación, persistencia de clave y rechazo de texto cifrado manipulado |
| `ScreenLoopQrTest` | Validación de cargas QR canónicas, sin esquema y rechazo de códigos ajenos |

### `player-tv`

| Archivo | Qué comprueba |
| --- | --- |
| `AmbientColorTest` | Interpolación de colores ambientales, lectura de bordes, persistencia de pistas ambientales, modo de visualización por pantalla e imágenes laterales |
| `PlaylistAndStorageTest` | Validación de PIN, bloqueo tras intentos fallidos, revocación de tokens, cifrado de configuración, migración de archivos en claro, escritura de fragmentos, verificación SHA-256, commit de video, subida consecutiva y recorte al reintentar desde un offset anterior |

### `controller-android`

| Archivo | Qué comprueba |
| --- | --- |
| `ScreenRepositoryTest` | Almacenamiento cifrado de tokens Bearer y migración de archivos en claro |
| `TvApiClientTest` | Emparejamiento con PIN, reanudación de subida por fragmentos con SHA-256, subida de imágenes laterales y eliminación de imágenes laterales |

## 📱 Pruebas que requieren dispositivo o emulador

La suite unitaria no cubre:

- Reproducción real con Media3/ExoPlayer en Android TV.
- Descubrimiento mDNS y UDP en una red local con dos dispositivos.
- Permisos, primer plano, `BOOT_COMPLETED` y supervivencia del servicio en segundo plano.
- Interfaz Compose, navegación con D-pad y escaneo QR con cámara.

Para validar estos flujos, instala los APK de depuración en una TV/emulador y un teléfono o emulador en la misma red:

```bash
gradle :player-tv:assembleDebug :controller-android:assembleDebug
adb install -r player-tv/build/outputs/apk/debug/player-tv-debug.apk
adb install -r controller-android/build/outputs/apk/debug/controller-android-debug.apk
```

Sigue los pasos de [instalacion-android-tv.md](instalacion-android-tv.md) y revisa [solucion-problemas-red.md](solucion-problemas-red.md) si el descubrimiento falla.

## 🔄 CI

El workflow `.github/workflows/build.yml` ejecuta `gradle test` junto con la compilación de ambos APK en push a `main` y `develop`, tags `v*`, Pull Requests y ejecuciones manuales. Los PR del mismo repositorio publican una pre-release temporal con los APK de prueba.

## 📝 Criterios para nuevas pruebas

- Añade pruebas para lógica de protocolo, almacenamiento, playlist, cifrado, cliente HTTP y validaciones.
- Mantén las pruebas sin dependencias de red, reloj real ni servicios externos.
- Si un cambio afecta a la reproducción o al emparejamiento, indica en el PR cómo se probó en dispositivo o emulador.
- Actualiza [docs/api.md](api.md) y [docs/arquitectura.md](arquitectura.md) si cambia el protocolo.
