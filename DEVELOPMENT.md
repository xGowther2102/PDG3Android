# Guía de Desarrollo y Compilación — PDG3Android

Documentación técnica principal sobre la arquitectura del proyecto, funcionamiento del launcher Android, compilación del motor nativo ARM64 (`libdod3.so`) y empaquetado de `.apk`.

---

## Documentación Detallada

| Guía | Español (Principal) | English |
| :--- | :--- | :--- |
| **Cómo funciona el Launcher** | [docs/es/ARQUITECTURA_LAUNCHER.md](docs/es/ARQUITECTURA_LAUNCHER.md) | [docs/en/LAUNCHER_ARCHITECTURE.md](docs/en/LAUNCHER_ARCHITECTURE.md) |
| **Compilación de `.so` y `.apk`** | [docs/es/COMPILACION_SO_Y_APK.md](docs/es/COMPILACION_SO_Y_APK.md) | [docs/en/BUILD_SO_AND_APK.md](docs/en/BUILD_SO_AND_APK.md) |

---

## Estructura del repositorio

```text
PDG3Android/
├── README.md                          ← Documentación principal en español
├── README.en.md                       ← Documentación en inglés
├── DEVELOPMENT.md                     ← Índice técnico de desarrollo y compilación
├── .gitignore                         ← Excluye datos locales, APKs, llaves de firma y compilaciones
├── assets/                            ← Logotipos, badges y recursos gráficos del repositorio
├── docs/
│   ├── es/                            ← Guías técnicas en español (principal)
│   ├── en/                            ← Guías técnicas en inglés
│   └── screenshots/                   ← Capturas del launcher y partida
├── releases/                          ← Carpeta local para APKs compilados (ignorada por Git)
├── _local_data/                       ← Archivos locales del usuario (ignorado)
└── dod3-recomp-android/               ← Código fuente del port y proyecto Android
    ├── CMakeLists.txt                 ← Configuración CMake del núcleo nativo ARM64 / Vulkan
    ├── src/                           ← Parches de runtime, VFS Android, cargador Vulkan (`android_vk_driver`), audio y runner SDL2
    ├── ps3recomp/                     ← Runtime HLE LV2, SPURS, RSX Vulkan y utilidades
    ├── recompiled_101/                ← Unidades C++ generadas localmente (ignoradas por Git)
    ├── spu/                           ← Código SPU generado localmente (ignorado por Git)
    ├── shaders/                       ← Shaders SPIR-V/HLSL del backend gráfico
    └── android/                       ← Proyecto Gradle Android
        ├── build.gradle
        ├── local.properties           ← Ruta del Android SDK local (ignorada por Git)
        ├── keystore.properties        ← Credenciales locales de firma Release (ignorada por Git)
        └── app/
            ├── build.gradle           ← Versiones, sabores (`stable` / `uipreview`), `useLegacyPackaging = true` y firma
            └── src/main/
                ├── AndroidManifest.xml
                ├── jniLibs/arm64-v8a/
                │   ├── libdod3.so                  ← Motor nativo compilado localmente (ignorado por Git)
                │   ├── libSDL2.so                  ← Capa multimedia SDL2 ARM64
                │   └── lib*_hook.so                ← Hooks nativos de `libadrenotools` (`hook_impl`, `main`, `file_redirect`, `gsl_alloc`)
                └── java/com/pdg3android/xgowther2102/
                    ├── LauncherActivity.java       ← Launcher horizontal, asistente en 4 pasos, ajustes, mods, trofeos, drivers GPU y novedades
                    ├── ConsoleTheme.java           ← Paletas visuales (`Carmesí Zero`, `Libro de Ramas`, `Monocromo`) y prompts por mando
                    ├── MenuBgmPlayer.java          ← Música de fondo del launcher (loop continuo, fade in/out, volumen)
                    ├── UiSfxPlayer.java            ← Efectos de sonido de interfaz vía `SoundPool`
                    ├── Dod3Activity.java           ← Actividad SDL2 en `:game`, HUD de métricas, Menú Rápido y salida segura
                    ├── DriverManager.java          ← Gestión de drivers GPU Vulkan vía `libadrenotools` y reversión automática a Stock
                    ├── DriverRepoClient.java       ← Catálogo e instalador de drivers Adreno / Turnip / Mali
                    ├── SaveBackupHelper.java       ← Exportación/importación portátil `.zip` de partidas y trofeos
                    ├── TrophyPackReader.java       ← Lectura de `TROPHY.TRP` y progreso local de trofeos
                    ├── PadLayoutEditorActivity.java← Editor visual del layout táctil sobre guías HUD
                    ├── PadEditorToolbar.java       ← Controles flotantes del editor de layout en partida
                    ├── VirtualPadView.java         ← Botones y palancas táctiles superpuestas
                    ├── ControllerPreviewView.java  ← Diagrama en vivo de controles y mando
                    ├── GamepadUtils.java           ← Detección de mandos Bluetooth/USB y glifos
                    ├── GamepadRemapper.java        ← Personalización de mapeo de botones/gatillos
                    ├── UpdateChecker.java          ← Comprobación y descarga de actualizaciones en GitHub Releases
                    ├── ApkFileProvider.java        ← FileProvider dinámico para instalación directa de APK
                    ├── MarkdownRenderer.java       ← Renderizado de notas de release
                    ├── CrashReporter.java          ← Captura de errores Java/nativos a `/sdcard/Drakengard3/logs/`
                    ├── LocaleHelper.java           ← Selector de idioma ES/EN en el launcher
                    └── IniStore.java               ← Lectura y escritura atómica de `dod3.ini`
```

---

## Resumen rápido de compilación

* **Requisitos:** JDK 17+, Android SDK (`compileSdk 34`, `minSdk 29`, `targetSdk 34`), Android NDK `27.x` / `28.x` (`arm64-v8a`), CMake `3.20+`, Ninja y Python 3.
* **Nativo (`libdod3.so`):** Configurar `dod3-recomp-android/build-android` con `android.toolchain.cmake` (`ANDROID_ABI=arm64-v8a`, `ANDROID_PLATFORM=android-29`, `ANDROID_STL=c++_static`, `-G Ninja`), compilar con Ninja y copiar con `llvm-strip --strip-unneeded` a `android/app/src/main/jniLibs/arm64-v8a/libdod3.so`. Ver detalles en [docs/es/COMPILACION_SO_Y_APK.md](docs/es/COMPILACION_SO_Y_APK.md).
* **APK con Gradle:**

```powershell
cd dod3-recomp-android\android
.\gradlew.bat :app:assembleStableDebug      # Debug
.\gradlew.bat :app:assembleStableRelease    # Release estable firmado
.\gradlew.bat :app:assembleUipreviewRelease # Preview paralelo firmado
```

Verificación con `apksigner`:

```powershell
apksigner verify --verbose --print-certs app\build\outputs\apk\stable\release\app-stable-release.apk
```
