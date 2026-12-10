# Compilación de `libdod3.so` y del `.apk` — PDG3Android

[Read in English](../en/BUILD_SO_AND_APK.md) · [Volver a DEVELOPMENT.md](../../DEVELOPMENT.md)

Esta guía detalla el flujo completo para compilar la biblioteca nativa ARM64 (`libdod3.so`) con el Android NDK y empaquetar/firmar el `.apk` final con Gradle.

---

## 1. Visión general de las dos capas

El binario distribuible de **PDG3Android** se construye en dos etapas independientes:

```text
[1] Capa Nativa (CMake + Ninja + Android NDK arm64-v8a)
    src/ + ps3recomp/ + recompiled_101/ + SDL2 + libadrenotools
                        │
                        ▼
        build-android/libdod3.so  ──(llvm-strip)──►  jniLibs/arm64-v8a/libdod3.so

[2] Capa Android (Gradle + Android SDK 34)
    java/ + res/ + assets/ + jniLibs/arm64-v8a/*.so
                        │
                        ▼
        assemble[Flavor][Debug|Release]  ──►  PDG3Android-vX.Y.Z-release.apk
```

* **Por qué están desacopladas:** Compilar Java/recursos en Gradle tarda segundos y no requiere recompilar cientos de unidades C++ si no hubo cambios en código nativo. `app/build.gradle` empaqueta directamente el binario `libdod3.so` colocado en `jniLibs/arm64-v8a/`.

---

## 2. Requisitos previos

* **JDK 17** o superior (`sourceCompatibility` / `targetCompatibility` configurados en Java 17).
* **Android SDK** (`compileSdk 34`, `minSdk 29`, `targetSdk 34`, `build-tools` recientes con `apksigner` y `aapt2`).
* **Android NDK** (probado con NDK `27.x` / `28.x`, ABI exclusivamente `arm64-v8a`).
* **CMake 3.20+** y **Ninja**.
* **Python 3** (utilizado durante pasos auxiliares de compilación del proyecto).

La ruta del SDK local se configura en `dod3-recomp-android/android/local.properties` (ignorado por Git):

```properties
sdk.dir=C:\\Android
```

---

## 3. Compilación de la biblioteca nativa (`libdod3.so`)

### 3.1 Entradas principales de `CMakeLists.txt`
En `dod3-recomp-android/CMakeLists.txt`, cuando `ANDROID` está activo:
* Se define `DOD3_LINUX ON` y `PS3RECOMP_RSX_VULKAN ON` para compilar el backend de renderizado Vulkan (`rsx_vulkan_engine.c`) y la integración con `SDL2`.
* Se agregan las fuentes específicas de plataforma (`src/kernel/android_vfs.cpp` y `src/kernel/android_vk_driver.cpp`) y el subproyecto `third_party_android/libadrenotools`.
* Se toma por defecto `DOD3_EBOOT=101`, buscando el código recompilado localmente en `dod3-recomp-android/recompiled_101/` (estos archivos generados localmente se excluyen del repositorio por tamaño y propiedad del usuario).
* El objetivo principal se declara como biblioteca compartida (`add_library(${PROJECT_NAME} SHARED ...)`), enlazando contra `SDL2::SDL2`, `Threads::Threads`, `dl`, `log`, `android` y `adrenotools`.

### 3.2 Configuración inicial con CMake + NDK

```powershell
$NDK = "C:\Android\ndk\28.2.13676358"
cd dod3-recomp-android

cmake -B build-android -G Ninja `
  -DCMAKE_TOOLCHAIN_FILE="$NDK\build\cmake\android.toolchain.cmake" `
  -DANDROID_ABI=arm64-v8a `
  -DANDROID_PLATFORM=android-29 `
  -DANDROID_STL=c++_static `
  -DCMAKE_BUILD_TYPE=Release
```

### 3.3 Compilación y control de recursos

Antes de lanzar una compilación en `build-android`, conviene verificar cuántos objetivos están pendientes:

```powershell
cmake --build build-android -- -n
```

* **Cambios pequeños/incrementales:** Si solo faltan pocos archivos C/C++ de soporte y el enlazado final, puede compilarse con paralelismo normal:
  ```powershell
  cmake --build build-android
  ```
* **Compilación limpia o con muchas unidades generadas (`-O3 -g`):** Las unidades de traducción grandes consumen bastante memoria RAM por proceso `clang++`. Conviene limitar los hilos paralelos (por ejemplo `-j 2` o `-j 4`) para mantener la estabilidad del equipo:
  ```powershell
  cmake --build build-android -j 3
  ```

### 3.4 Strip de símbolos y colocación en `jniLibs`

El archivo `libdod3.so` resultante de una compilación con información de depuración puede ocupar varios gigabytes. Antes de empaquetar el `.apk`, debe copiarse sin símbolos innecesarios usando `llvm-strip` del NDK:

```powershell
$STRIP = "$NDK\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-strip.exe"
$JNI_DIR = "android\app\src\main\jniLibs\arm64-v8a"

& $STRIP --strip-unneeded -o "$JNI_DIR\libdod3.so" "build-android\libdod3.so"
Remove-Item "build-android\libdod3.so"
```

### 3.5 Bibliotecas compañeras y `useLegacyPackaging`

Dentro de `dod3-recomp-android/android/app/src/main/jniLibs/arm64-v8a/` conviven junto a `libdod3.so`:
* `libSDL2.so`
* Hooks nativos requeridos por `libadrenotools`: `libhook_impl.so`, `libmain_hook.so`, `libfile_redirect_hook.so`, `libgsl_alloc_hook.so`.

En `app/build.gradle` se mantiene `packagingOptions { jniLibs { useLegacyPackaging = true } }` para garantizar que el instalador extraiga los `.so` en el directorio nativo en disco (necesario para carga dinámica `dlopen` de hooks y drivers personalizados en Android).

---

## 4. Empaquetado y firma del `.apk` (Gradle)

### 4.1 Canales / sabores (`productFlavors`)
`dod3-recomp-android/android/app/build.gradle` define la dimensión `channel` con dos sabores que pueden instalarse simultáneamente en el mismo teléfono:
* `stable`: Paquete base `com.pdg3android.xgowther2102`, etiqueta `@string/app_name` (`PDG3Android`).
* `uipreview`: Añade sufijo `.uipreview` al `applicationId`, etiqueta `PDG3 UI Preview` y su propia autoridad de `ApkFileProvider` (`${applicationId}.apkprovider`) para pruebas paralelas sin reemplazar la versión estable.

### 4.2 Compilación Debug
```powershell
cd dod3-recomp-android\android
.\gradlew.bat :app:assembleStableDebug
# Salida: app\build\outputs\apk\stable\debug\app-stable-debug.apk
```

### 4.3 Configuración de firma Release
Para firmar la variante `Release` sin exponer credenciales en Git, crear `dod3-recomp-android/android/keystore.properties` (ignorado en `.gitignore`):

```properties
storeFile=../../../_keys/pdg3android-release.jks
storePassword=TU_PASSWORD_KEYSTORE
keyAlias=pdg3android
keyPassword=TU_PASSWORD_KEY
```

Como alternativa (útil en entornos automatizados o CI), Gradle también acepta las variables de entorno `PDG3_STORE_FILE`, `PDG3_STORE_PASSWORD`, `PDG3_KEY_ALIAS` y `PDG3_KEY_PASSWORD`.

### 4.4 Compilación Release firmada

```powershell
cd dod3-recomp-android\android

# Canal estable
.\gradlew.bat :app:assembleStableRelease
# Salida: app\build\outputs\apk\stable\release\app-stable-release.apk

# Canal UI Preview
.\gradlew.bat :app:assembleUipreviewRelease
# Salida: app\build\outputs\apk\uipreview\release\app-uipreview-release.apk
```

---

## 5. Verificación e instalación por ADB

Tras generar el `.apk`, validar firma criptográfica, metadatos y hash antes de distribuir o instalar:

```powershell
$BT = "C:\Android\build-tools\36.0.0"
$APK = "app\build\outputs\apk\stable\release\app-stable-release.apk"

# 1. Validar firma v2/v3
& "$BT\apksigner.bat" verify --verbose --print-certs $APK

# 2. Confirmar package ID, versionCode, versionName y appLabel
& "$BT\aapt2.exe" dump badging $APK | Select-String "^package:|^application-label"

# 3. Obtener SHA-256 para notas de release
Get-FileHash -Algorithm SHA256 $APK

# 4. Instalar conservando datos en dispositivo conectado
adb install -r $APK
```

---

## 6. Reglas de higiene del repositorio

Nunca versionar en Git:
* Archivos propietarios del juego (`.iso`, `.pkg`, `.rap`, `.edat`, carpetas `game/`, `dlc/`, `mods/`, `elf/`, `cache/`).
* Código recompilado generado localmente (`recompiled_101/`, `spu/`, `out/`).
* Binarios compilados (`.so` generado `libdod3.so`, `.apk`, `.aab`) ni carpetas `build*` / `.gradle/`.
* Credenciales ni rutas locales (`local.properties`, `keystore.properties`, `*.jks`, `*.keystore`).
