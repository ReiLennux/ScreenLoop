# Despliegue, firma y publicación

El repositorio usa GitHub Actions para probar, compilar, firmar opcionalmente y publicar los APK de ScreenLoop. Esta guía cubre el flujo completo desde una rama de trabajo hasta un Release descargable.

## Estrategia de ramas

- `develop` es la rama de integración. Los cambios entran desde ramas `feat/...`, `fix/...` o `docs/...` mediante Pull Request.
- `main` es la rama estable. Solo recibe cambios ya probados desde `develop` mediante Pull Request.
- Los tags `vX.Y.Z` se crean sobre `main` y disparan la publicación del Release oficial.

El workflow `.github/workflows/build.yml` se ejecuta en:

- `push` a `main` y `develop`.
- `push` de tags `v*`.
- `pull_request` hacia `main` o `develop`, incluidos eventos de cierre para limpiar la pre-release del PR.
- `workflow_dispatch` para lanzar una ejecución manual.

Las ejecuciones del mismo ref se agrupan con `concurrency`; en Pull Requests se cancela la ejecución anterior cuando llega un commit nuevo.

## Qué hace el workflow

1. Configura JDK 17, Android SDK (`platforms;android-37.2` y `build-tools;36.0.0`) y Gradle 9.6.0.
2. Ejecuta `gradle test` para todos los módulos.
3. Compila `:player-tv:assembleDebug` y `:controller-android:assembleDebug`.
4. Si existen los cuatro secretos de firma, compila también `:player-tv:assembleRelease` y `:controller-android:assembleRelease` con firma inyectada desde Gradle.
5. Copia los APK a `dist/` con los nombres públicos `screenloop-...apk`.
6. Genera `dist/SHA256SUMS` y, en tags `v*`, atestigua la procedencia de los APK con `actions/attest-build-provenance`.
7. Sube los APK y `SHA256SUMS` como artifact del workflow.
8. En Pull Requests del mismo repositorio, publica una pre-release `pr-<número>` y comenta los enlaces de descarga en el PR.
9. En tags `v*`, crea un GitHub Release con los APK, `SHA256SUMS` y notas generadas automáticamente.
10. Al cerrar un Pull Request, elimina la pre-release `pr-<número>` y su tag.

Los Pull Requests provenientes de forks no publican pre-releases porque no tienen permiso de escritura sobre las releases del repositorio, pero sí ejecutan tests y compilan artefactos.

## Secretos de firma

Sin secretos de firma el workflow sigue funcionando y publica APK de depuración. Para publicar APK de release firmados, crea un keystore y configura cuatro secretos en **Settings > Secrets and variables > Actions** del repositorio:

```bash
keytool -genkeypair -v \
  -keystore screenloop-release.keystore \
  -alias screenloop \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000

base64 -w0 screenloop-release.keystore > screenloop-release.keystore.b64
```

Configuración con GitHub CLI:

```bash
gh secret set SIGNING_KEYSTORE_BASE64 < screenloop-release.keystore.b64
gh secret set SIGNING_KEYSTORE_PASSWORD
gh secret set SIGNING_KEY_ALIAS
gh secret set SIGNING_KEY_PASSWORD
```

Los nombres de los secretos deben coincidir exactamente:

- `SIGNING_KEYSTORE_BASE64`: keystore completo en base64 de una sola línea.
- `SIGNING_KEYSTORE_PASSWORD`: contraseña del keystore.
- `SIGNING_KEY_ALIAS`: alias de la clave.
- `SIGNING_KEY_PASSWORD`: contraseña de la clave.

Guarda el keystore y sus contraseñas en un lugar seguro fuera del repositorio. Android exige la misma firma para actualizar una app instalada; si pierdes el keystore no podrás actualizar las instalaciones existentes sin desinstalar y volver a instalar. Borra el archivo `.b64` local después de configurar los secretos y nunca lo subas al repositorio.

El workflow decodifica el keystore a `release.keystore`, pasa las propiedades `-Pandroid.injected.signing.*` a Gradle y elimina el archivo al terminar.

## Versionado

La versión está definida manualmente en dos lugares:

- `player-tv/build.gradle.kts`: `versionCode` y `versionName`.
- `controller-android/build.gradle.kts`: `versionCode` y `versionName`.

Usa versionado semántico `MAJOR.MINOR.PATCH`. Incrementa `versionCode` en cada release que se publique en el mismo canal, porque Android lo usa para decidir si una actualización es más reciente. Mantén la misma versión en ambas apps para que el protocolo y los APK se publiquen juntos.

## Publicar una versión

1. Asegúrate de que `develop` está estable y actualizada.
2. Actualiza `versionCode` y `versionName` en ambos módulos y confirma el cambio.
3. Abre y fusiona un Pull Request de `develop` hacia `main`.
4. Espera a que el workflow de `main` termine en verde.
5. Crea y sube un tag anotado:

```bash
git checkout main
git pull --ff-only
git tag -a v0.1.0 -m "ScreenLoop 0.1.0"
git push origin v0.1.0
```

6. Observa la ejecución del workflow disparada por el tag. Debe publicar `screenloop-player-tv-debug.apk`, `screenloop-controller-android-debug.apk`, los APK `-release.apk` si hay firma configurada, `SHA256SUMS` y el Release con notas automáticas.
7. Verifica el Release en GitHub y comprueba las descargas antes de anunciarlo.

Si un tag se subió por error, no reutilices la misma versión para un artefacto distinto: elimina el Release y el tag si aún no se distribuyó, corrige y publica una versión de parche nueva.

## Verificar descargas y procedencia

Cada Release incluye `SHA256SUMS`. Para comprobar la integridad de los archivos descargados:

```bash
sha256sum -c SHA256SUMS
```

Los APK de tags `v*` también tienen attestation de procedencia de GitHub. Para verificarla con GitHub CLI:

```bash
gh attestation verify screenloop-player-tv-release.apk --repo ReiLennux/ScreenLoop
gh attestation verify screenloop-controller-android-release.apk --repo ReiLennux/ScreenLoop
```

La verificación comprueba que el archivo fue construido por el workflow de este repositorio a partir de un commit concreto. Requiere que el repositorio tenga habilitada la escritura de attestations para el `GITHUB_TOKEN`, que el workflow solicita con los permisos `attestations: write` e `id-token: write`.

## Pre-releases de Pull Request

Cada PR del mismo repositorio recibe una release temporal con tag `pr-<número>` y los APK de depuración. El comentario del PR se actualiza en cada commit con los enlaces directos. Al cerrar el PR, el job `cleanup-pr-preview` elimina la release y el tag. Las releases `pr-*` son siempre pre-releases y no deben usarse en producción.

## Política de privacidad y GitHub Pages

La política de privacidad está en `docs/privacidad.html` y el portal público en `docs/index.html`. El workflow `.github/workflows/pages.yml` publica la carpeta `docs` en GitHub Pages al hacer push a `main`.

Para activarlo por primera vez, en **Settings > Pages** selecciona **GitHub Actions** como origen. La URL pública queda en:

- `https://reilennux.github.io/ScreenLoop/privacidad.html`
- `https://reilennux.github.io/ScreenLoop/`

Esa URL es la que enlaza el botón **Política de privacidad** de las secciones Acerca de de ambas apps y la que se indica en Google Play Console.

## Preparación del repositorio en GitHub

Configuración recomendada antes de distribuir el proyecto:

- Descripción del repositorio: digital signage local para Android TV con control por teléfono.
- Topics sugeridos: `android`, `android-tv`, `digital-signage`, `kotlin`, `jetpack-compose`, `ktor`, `media3`, `self-hosted`.
- Imagen social en **Settings > General > Social preview** usando el logotipo o una captura de la app.
- Protección de ramas en `main` y `develop`: exigir Pull Request, revisión y el check del workflow `Build ScreenLoop APKs`.
- Permisos de Actions: lectura y escritura para `GITHUB_TOKEN` en el repositorio, necesarios para publicar Releases y comentar PRs.
- Secretos de firma configurados si se van a distribuir builds de release.
- Activar **Private vulnerability reporting** o indicar el canal de seguridad en `SECURITY.md`.
- Dependabot habilitado mediante `.github/dependabot.yml` para actualizar dependencias de Gradle y acciones de GitHub.

## Canales de distribución

El canal principal es **GitHub Releases**. Los archivos publicados son APK directos, sin Google Play. Esto implica que el usuario debe permitir la instalación desde fuentes desconocidas o instalar por ADB.

- **APK debug:** útil para pruebas y para PRs. Se firma con la clave de depuración y no debe distribuirse como build estable.
- **APK release:** solo se genera si hay secretos de firma. Es el recomendado para instalaciones reales y para conservar datos al actualizar.
- **ADB:** útil para flotas gestionadas o instalaciones por red.
- **Tiendas alternativas:** si se publica en una tienda distinta de Google Play, revisa sus requisitos de firma, contenido y licencia.

ScreenLoop se distribuye bajo AGPL-3.0. Si publicas una versión modificada o la ofreces como servicio en red, debes cumplir las obligaciones de la licencia y publicar el código fuente correspondiente.

## Lista de comprobación antes de publicar

- `gradle test` pasa en local o en el PR.
- `versionCode` incrementado y `versionName` actualizado en ambas apps.
- `gradle :player-tv:assembleDebug :controller-android:assembleDebug` compila sin errores.
- El PR de `develop` a `main` está aprobado y con CI en verde.
- El tag `vX.Y.Z` apunta al commit correcto de `main`.
- El Release contiene ambos APK, `-release.apk` si se firmó, `SHA256SUMS` y notas.
- La attestation de procedencia se verifica con `gh attestation verify`.
- La instalación limpia y la actualización sobre una versión anterior funcionan en TV y teléfono.
- La documentación de instalación y la versión del README coinciden con la release.

## Solución de problemas de CI

- **No se generan APK release:** faltan uno o más secretos de firma. Revisa que los cuatro nombres existan y que el keystore base64 sea válido.
- **Falla la verificación de attestation:** comprueba los permisos `id-token: write` y `attestations: write` del workflow y que la release se haya creado desde un tag `v*` del repositorio, no desde un fork.
- **Falla `gradle test` o la compilación:** confirma las versiones de JDK (17), Gradle (9.6.0), `platforms;android-37.2` y `build-tools;36.0.0` usadas en `.github/workflows/build.yml`.
- **La pre-release del PR no se actualiza:** verifica que el PR sea del mismo repositorio y que Actions tenga permiso de escritura en contents.
- **La instalación de una actualización falla con firma distinta:** la versión instalada se firmó con otra clave. Desinstala o usa siempre el mismo keystore para todos los releases.
