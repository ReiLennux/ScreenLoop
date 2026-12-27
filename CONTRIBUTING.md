# Contribución

Gracias por contribuir a ScreenLoop. El proyecto usa Kotlin, Jetpack Compose, Media3, Ktor, Hilt y Gradle. Antes de abrir un Pull Request, revisa esta guía.

## Flujo de trabajo

1. Crea una rama desde `develop` con un nombre descriptivo: `feat/...`, `fix/...`, `docs/...` o `refactor/...`.
2. Mantén los cambios enfocados en un objetivo concreto.
3. Ejecuta tests y compilación local antes de abrir el PR.
4. Abre el Pull Request hacia `develop` usando la plantilla del repositorio.
5. Los cambios pasan por CI: tests y compilación de ambos APK. En PRs del mismo repositorio se publica además una pre-release `pr-<número>` con los APK de prueba.
6. Cuando el PR esté aprobado y en verde, se fusiona en `develop`. Los cambios estables pasan de `develop` a `main` mediante otro PR.

## Entorno local

Requisitos:

- JDK 17.
- Android SDK con `platforms;android-37.2` y `build-tools;36.0.0`.
- Gradle 9.6.0.

Comandos:

```bash
# Tests unitarios
gradle test

# Compilar APK de depuración
gradle :player-tv:assembleDebug :controller-android:assembleDebug

# Compilar APK de release sin firmar
gradle :player-tv:assembleRelease :controller-android:assembleRelease
```

Para probar en dispositivos:

```bash
adb install -r player-tv/build/outputs/apk/debug/player-tv-debug.apk
adb install -r controller-android/build/outputs/apk/debug/controller-android-debug.apk
```

## Convenciones de código

- Sigue el estilo oficial de Kotlin (`kotlin.code.style=official`).
- Mantén la separación por módulos: `shared` para modelos y protocolo, `player-tv` para el reproductor y servidor, `controller-android` para el control remoto.
- Los identificadores y comentarios del código pueden estar en inglés o español, pero mantén la coherencia con el archivo que edites.
- No añadas dependencias que requieran internet en tiempo de ejecución ni servicios en la nube. ScreenLoop funciona 100% en red local.
- Los cambios de protocolo o API deben actualizar `shared`, la documentación de [docs/api.md](docs/api.md) y, si aplica, [docs/arquitectura.md](docs/arquitectura.md).
- Los textos de interfaz nuevos deben ir en los recursos `strings.xml` correspondientes.
- Usa los recursos vectoriales existentes para iconos; no añadas PNG de launcher si no es necesario.

## Tests

- Añade o actualiza tests unitarios para lógica de protocolo, almacenamiento, playlist, cifrado, cliente HTTP o validaciones.
- Los tests de todos los módulos se ejecutan con `gradle test`.
- Si un cambio afecta a la app de TV o al controlador, indica en el PR cómo lo probaste en dispositivo o emulador.

## Commits y Pull Requests

- Usa mensajes claros, preferiblemente con prefijo de tipo y alcance: `feat(player-tv): ...`, `fix(controller): ...`, `docs: ...`.
- Explica el problema, la solución y las pruebas realizadas en la descripción del PR.
- Marca la lista de comprobación de la plantilla del PR.
- No subas keystores, contraseñas, tokens, archivos `.env` ni APK generados al repositorio.
- Mantén la documentación actualizada si cambias instalación, despliegue, API o arquitectura.

## Seguridad y licencia

- Para vulnerabilidades, sigue [SECURITY.md](SECURITY.md) en lugar de abrir un issue público.
- Al contribuir aceptas que tu aportación se publique bajo la licencia AGPL-3.0 del proyecto.
