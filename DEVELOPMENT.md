# Guía de Desarrollo y Compilación — PDG3Android

Documentación técnica sobre la estructura del repositorio, compilación del motor nativo ARM64 (`libdod3.so`), firma de variantes **Debug** / **Release** y organización para GitHub.

---

## Estructura del repositorio

```text
PDG3Android/
├── README.md                          ← Documentación principal en español
├── README.en.md                       ← Documentación en inglés
├── DEVELOPMENT.md                     ← Guía técnica de compilación
├── .gitignore                         ← Excluye datos locales, APKs, llaves de firma y compilaciones
├── assets/                            ← Recursos visuales del proyecto (ícono, banners y logotipo)
├── docs/screenshots/                  ← Capturas verificadas del launcher y partida
├── releases/                          ← Carpeta local para APKs compilados (ignorada por Git)
├── _local_data/                       ← Archivos locales pesados del usuario (ISO, DLCs, Update, mods; ignorado)
└── dod3-recomp-android/               ← Código fuente del port y proyecto Android
    ├── CMakeLists.txt                 ← Configuración CMake del núcleo recompilado ARM64 / Vulkan
    ├── src/                           ← Parches UE3, VFS Android, loader Vulkan (`android_vk_driver`), audio MP3, cheats y runner SDL2
    ├── ps3recomp/                     ← Runtime HLE LV2, SPURS, RSX Vulkan y utilidades
    ├── recompiled_101/                ← Funciones PPU recompiladas estáticamente (generadas localmente; ignoradas por Git)
    ├── spu/                           ← Código SPU generado localmente a partir del binario legítimo (ignorado por Git)
    ├── shaders/                       ← Shaders SPIR-V/HLSL del backend gráfico
    ├── branding/                      ← Activos de marca del port Android
    └── android/                       ← Proyecto Gradle Android
        ├── build.gradle
        ├── keystore.properties        ← Configuración local de firma Release (ignorada por Git)
        └── app/
            ├── build.gradle           ← Configuración de versión, SDK (`useLegacyPackaging = true`) y firma Debug/Release
            └── src/main/
                ├── jniLibs/arm64-v8a/
                │   ├── libdod3.so                  ← Motor nativo compilado localmente (ignorado por Git)
                │   └── lib*_hook.so                ← Hooks nativos de `libadrenotools` (`hook_impl`, `main`, `file_redirect`, `gsl_alloc`)
                └── java/com/pdg3android/xgowther2102/
                    ├── LauncherActivity.java       ← Launcher, asistente en 4 pasos, perfiles, mods, trofeos, trucos base/exp., Drivers GPU (Exp.) y visor de errores
                    ├── Dod3Activity.java           ← Actividad SDL2 en `:game`, HUD, Menú Rápido en vivo, toast de trofeos y salida segura con espera de guardado
                    ├── DriverManager.java          ← Gestión de drivers GPU Vulkan experimentales vía `libadrenotools` y reversión automática a Stock
                    ├── DriverRepoClient.java       ← Catálogo online e instalador automático de drivers (Adreno / Mali PanVK)
                    ├── SaveBackupHelper.java       ← Exportación/importación portátil `.zip` de partidas y trofeos
                    ├── TrophyPackReader.java       ← Lectura de `TROPHY.TRP` y estado de trofeos `NPWR04682`
                    ├── PadLayoutEditorActivity.java← Editor visual en vivo del layout táctil (`Zero`, etc.)
                    ├── PadEditorToolbar.java       ← Barra de controles del editor de layout en partida
                    ├── VirtualPadView.java         ← Controles táctiles por plantilla
                    ├── ControllerPreviewView.java  ← Vista previa de plantilla táctil / mando
                    ├── GamepadUtils.java           ← Detección, mapeo y glifos de mandos Bluetooth/USB
                    ├── UpdateChecker.java          ← Verificación e instalación de actualizaciones vía GitHub Releases
                    ├── ApkFileProvider.java        ← FileProvider interno para instalación directa del APK
                    ├── MarkdownRenderer.java       ← Renderizado de notas de versión en el actualizador
                    ├── CrashReporter.java          ← Captura de fallos Java/nativos y exportación a `.txt`
                    ├── LocaleHelper.java           ← Cambio de idioma ES/EN del launcher
                    └── IniStore.java               ← Lectura/escritura atómica de `dod3.ini`
```

---

## Requisitos de compilación

* **JDK 17** o superior
* **Android SDK** (`compileSdk 34`, `minSdk 26`, `targetSdk 34`, `CMake 3.22.1`)
* **Android NDK** (`27.x` / `28.x` para `arm64-v8a`) y **Ninja**
* **Python 3**

La ruta del SDK local se define en `dod3-recomp-android/android/local.properties` (por ejemplo: `sdk.dir=C:\\Android`).

---

## Compilación de `libdod3.so` y del APK

### 1. Biblioteca nativa (`libdod3.so`)
Se compila en `dod3-recomp-android/build-android/` con el toolchain CMake de Android para `arm64-v8a` y se copia en `dod3-recomp-android/android/app/src/main/jniLibs/arm64-v8a/libdod3.so` tras aplicar `llvm-strip --strip-unneeded` (eliminando la copia temporal sin strip para mantener ligero el disco). `app/build.gradle` mantiene `useLegacyPackaging = true` para extraer correctamente `libdod3.so` y los hooks nativos de `libadrenotools` en tiempo de ejecución.

### 2. Variante **Debug**
```powershell
cd dod3-recomp-android\android
.\gradlew.bat assembleDebug
# Salida: app/build/outputs/apk/debug/app-debug.apk
```

### 3. Variante **Release** firmada
Para que `assembleRelease` genere un APK firmado listo para distribución, configurar `dod3-recomp-android/android/keystore.properties` (ignorado por Git):

```properties
storeFile=../../../_keys/pdg3android-release.jks
storePassword=PASSWORD_KEYSTORE
keyAlias=pdg3android
keyPassword=PASSWORD_KEY
```

También es posible suministrar las credenciales mediante variables de entorno (`PDG3_STORE_FILE`, `PDG3_STORE_PASSWORD`, `PDG3_KEY_ALIAS` y `PDG3_KEY_PASSWORD`):

```powershell
cd dod3-recomp-android\android
.\gradlew.bat assembleRelease
# Salida: app/build/outputs/apk/release/app-release.apk
```

Para validar la firma criptográfica del binario generado:

```powershell
apksigner verify --verbose --print-certs app\build\outputs\apk\release\app-release.apk
```

---

## Convenciones para GitHub

* Nunca incluir archivos `.iso`, `.pkg`, `.rap`, `.edat`, salidas generadas del recompilador (`recompiled_101/`, `spu/`, `elf/`, `out/`), `libdod3.so` compilado, configuraciones locales (`local.properties`) ni llaves `.jks` / `keystore.properties` dentro de commits.
* Publicar los `.apk` firmados (como `PDG3Android-vX.Y.Z-release.apk`, p. ej. `PDG3Android-v0.6.5.1-release.apk`) como adjuntos en la sección **GitHub Releases** de cada versión etiquetada.
