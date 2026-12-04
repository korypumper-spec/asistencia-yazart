# Control de Asistencia — Proyecto Android Nativo (Kotlin + Jetpack Compose)

Aplicación Android 100% offline para la gestión de eventos, directorio general de personal sin duplicados, confirmación y registro de asistencia efectiva, estadísticas automáticas, exportación a Excel (.xlsx) y PDF imprimible, respaldos ZIP con validación SHA-256 para migración entre dispositivos y envío por WhatsApp / WhatsApp Business mediante Android Sharesheet.

## Arquitectura técnica
- **Lenguaje**: Kotlin 2.1 + Coroutines & Flow
- **UI**: Jetpack Compose + Material Design 3 (`#16A34A`, `#15803D`, `#FFFFFF`, `#F3F4F6`, `#374151`)
- **Persistencia local**: Room Database (SQLite permanente con claves foráneas, índices únicos y transacciones atómicas)
- **Patrón**: MVVM + Repository Pattern + Navigation Compose (5 pestañas inferiores: Inicio, Eventos, Personal, Reportes, Configuración)
- **Exportación Excel**: Apache POI (`XSSFWorkbook`) con logotipo, autofiltros y hoja de estadísticas
- **Exportación PDF**: Android `PdfDocument` multipágina (vertical y horizontal) con logotipo editable y líneas de firma
- **Respaldos y migración**: `ZipOutputStream` / `ZipInputStream` + JSON + SHA-256
- **Compartir**: `FileProvider` + Android Sharesheet (`Intent.ACTION_SEND`) compatible con WhatsApp y WhatsApp Business

## Compilación automática en GitHub (GitHub Actions)

El proyecto incluye flujos de compilación listos para GitHub Actions tanto para el repositorio completo (`.github/workflows/android-build.yml` en la raíz) como para el paquete Android independiente (`ControlDeAsistencia_Android_Kotlin_Proyecto.zip`).

### Opción A: Subir el repositorio completo a GitHub
1. Crea un repositorio en GitHub (rama `main` o `master`) y sube el contenido completo del proyecto.
2. GitHub ejecutará automáticamente `.github/workflows/android-build.yml`, validando pruebas Web/dominio y compilando la app Android con JDK 17 y Gradle 8.10.2.

### Opción B: Usar solo el paquete Android descargado desde Configuración
1. En la pestaña **Configuración**, descarga **Descargar Proyecto Android (.zip)**.
2. Descomprime el archivo: en la raíz ya vienen `.github/workflows/android-build.yml`, `build.gradle.kts`, `settings.gradle.kts`, `gradle/` y `app/`.
3. Sube esa carpeta a tu repositorio en GitHub (`git init`, `git add .`, `git commit -m "Initial Android app"`, `git push -u origin main`).

### Descargar el APK o AAB compilado
1. En GitHub, entra a la pestaña **Actions**.
2. Selecciona la ejecución más reciente (o pulsa **Run workflow** manualmente).
3. Al finalizar, descarga el artefacto `control-de-asistencia-android-apk-aab` (o `control-de-asistencia-android-builds`), que contiene:
   - `app-debug.apk`: listo para instalar directamente en teléfonos/tabletas Android.
   - `app-release-unsigned.apk` / `app-release.apk` y `app-release.aab` para Google Play.

### Firma opcional de Release y Play Store (GitHub Secrets)
Si deseas que el APK Release y el AAB salgan firmados con tu certificado, agrega estos 4 secretos en **Settings → Secrets and variables → Actions**:
- `ANDROID_KEYSTORE_BASE64`: tu archivo `.jks` codificado en Base64 (`base64 -w 0 release.jks`).
- `ANDROID_KEYSTORE_PASSWORD`: contraseña del keystore.
- `ANDROID_KEY_ALIAS`: alias de la llave.
- `ANDROID_KEY_PASSWORD`: contraseña de la llave.

## Compilación local en Android Studio
1. Abrir el proyecto en Android Studio Ladybug o superior (JDK 17).
2. Ejecutar pruebas unitarias:
   ```bash
   ./gradlew testDebugUnitTest
   ```
3. Generar APK de depuración:
   ```bash
   ./gradlew assembleDebug
   ```
4. Generar APK de distribución y AAB para Google Play:
   ```bash
   ./gradlew assembleRelease bundleRelease
   ```
