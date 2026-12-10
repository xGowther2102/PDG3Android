# Building `libdod3.so` and the `.apk` — PDG3Android

[Leer en Español](../es/COMPILACION_SO_Y_APK.md) · [Back to DEVELOPMENT.md](../../DEVELOPMENT.md)

This guide covers building the native `arm64-v8a` runtime library (`libdod3.so`) with the Android NDK and packaging/signing the Android `.apk` with Gradle.

---

## 1. Two-Layer Build Pipeline

**PDG3Android** separates native C/C++ compilation from Android APK packaging:

```text
[1] Native Layer (CMake + Ninja + Android NDK arm64-v8a)
    src/ + ps3recomp/ + recompiled_101/ + SDL2 + libadrenotools
                        │
                        ▼
        build-android/libdod3.so  ──(llvm-strip)──►  jniLibs/arm64-v8a/libdod3.so

[2] Android Layer (Gradle + Android SDK 34)
    java/ + res/ + assets/ + jniLibs/arm64-v8a/*.so
                        │
                        ▼
        assemble[Flavor][Debug|Release]  ──►  PDG3Android-vX.Y.Z-release.apk
```

* **Why split them:** Java/resource-only changes rebuild in seconds with Gradle without re-running CMake or recompiling large C++ translation units. `app/build.gradle` directly packages the pre-stripped `libdod3.so` staged in `jniLibs/arm64-v8a/`.

---

## 2. Prerequisites

* **JDK 17** or newer (configured for Java 17 source/target compatibility).
* **Android SDK** (`compileSdk 34`, `minSdk 29`, `targetSdk 34`, modern `build-tools` including `apksigner` and `aapt2`).
* **Android NDK** (`27.x` / `28.x`, targeting `arm64-v8a`).
* **CMake 3.20+** and **Ninja**.
* **Python 3** (used by auxiliary build steps).

Set your local SDK location in `dod3-recomp-android/android/local.properties` (ignored by Git):

```properties
sdk.dir=C:\\Android
```

---

## 3. Building the Native Library (`libdod3.so`)

### 3.1 Key `CMakeLists.txt` Targets for Android
When `ANDROID` is enabled in `dod3-recomp-android/CMakeLists.txt`:
* `DOD3_LINUX ON` and `PS3RECOMP_RSX_VULKAN ON` enable the Vulkan rendering backend (`rsx_vulkan_engine.c`) and `SDL2` window/input bridge.
* Platform sources (`src/kernel/android_vfs.cpp` and `src/kernel/android_vk_driver.cpp`) and `third_party_android/libadrenotools` are added automatically.
* `DOD3_EBOOT` defaults to `101`, reading locally generated recompiled sources from `dod3-recomp-android/recompiled_101/` (excluded from Git).
* The main target is built as a shared library (`add_library(${PROJECT_NAME} SHARED ...)`), linked against `SDL2::SDL2`, `Threads::Threads`, `dl`, `log`, `android`, and `adrenotools`.

### 3.2 Configure CMake with the NDK Toolchain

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

### 3.3 Compile & Manage System Resources

Check pending targets first via Ninja dry-run:

```powershell
cmake --build build-android -- -n
```

* **Small incremental edits:** Compile directly with default parallelism:
  ```powershell
  cmake --build build-android
  ```
* **Clean or heavy multi-unit builds (`-O3 -g`):** Generated C++ translation units require significant RAM per `clang++` worker; cap concurrency (e.g. `-j 2` to `-j 4`) to keep system memory responsive:
  ```powershell
  cmake --build build-android -j 3
  ```

### 3.4 Strip Debug Symbols & Stage into `jniLibs`

Unstripped `libdod3.so` binaries can be several gigabytes. Strip unneeded symbols directly into `jniLibs/arm64-v8a/` and delete the large temporary copy:

```powershell
$STRIP = "$NDK\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-strip.exe"
$JNI_DIR = "android\app\src\main\jniLibs\arm64-v8a"

& $STRIP --strip-unneeded -o "$JNI_DIR\libdod3.so" "build-android\libdod3.so"
Remove-Item "build-android\libdod3.so"
```

### 3.5 Companion `.so` Libraries & `useLegacyPackaging`

Alongside `libdod3.so`, `dod3-recomp-android/android/app/src/main/jniLibs/arm64-v8a/` bundles:
* `libSDL2.so`
* `libadrenotools` hook libraries: `libhook_impl.so`, `libmain_hook.so`, `libfile_redirect_hook.so`, `libgsl_alloc_hook.so`.

`app/build.gradle` enables `packagingOptions { jniLibs { useLegacyPackaging = true } }` so Android extracts native libraries onto disk at install time, allowing runtime `dlopen` hooks for custom Vulkan drivers.

---

## 4. Packaging & Signing the `.apk` (Gradle)

### 4.1 Product Flavors (`channel`)
`dod3-recomp-android/android/app/build.gradle` defines two side-by-side installable flavors:
* `stable`: Base package `com.pdg3android.xgowther2102`, app label `@string/app_name` (`PDG3Android`).
* `uipreview`: Uses `.uipreview` `applicationIdSuffix`, label `PDG3 UI Preview`, and isolated `ApkFileProvider` authority (`${applicationId}.apkprovider`) for parallel testing alongside `stable`.

### 4.2 Debug Build
```powershell
cd dod3-recomp-android\android
.\gradlew.bat :app:assembleStableDebug
# Output: app\build\outputs\apk\stable\debug\app-stable-debug.apk
```

### 4.3 Release Signing Setup
Create `dod3-recomp-android/android/keystore.properties` (ignored by Git):

```properties
storeFile=../../../_keys/pdg3android-release.jks
storePassword=YOUR_KEYSTORE_PASSWORD
keyAlias=pdg3android
keyPassword=YOUR_KEY_PASSWORD
```

Alternatively, supply `PDG3_STORE_FILE`, `PDG3_STORE_PASSWORD`, `PDG3_KEY_ALIAS`, and `PDG3_KEY_PASSWORD` via environment variables.

### 4.4 Signed Release Builds

```powershell
cd dod3-recomp-android\android

# Stable release channel
.\gradlew.bat :app:assembleStableRelease
# Output: app\build\outputs\apk\stable\release\app-stable-release.apk

# UI Preview channel
.\gradlew.bat :app:assembleUipreviewRelease
# Output: app\build\outputs\apk\uipreview\release\app-uipreview-release.apk
```

---

## 5. Verification & ADB Installation

Always verify signatures, package metadata, and checksums after building:

```powershell
$BT = "C:\Android\build-tools\36.0.0"
$APK = "app\build\outputs\apk\stable\release\app-stable-release.apk"

# 1. Verify v2/v3 APK signature
& "$BT\apksigner.bat" verify --verbose --print-certs $APK

# 2. Check package ID, versionName, versionCode, and labels
& "$BT\aapt2.exe" dump badging $APK | Select-String "^package:|^application-label"

# 3. Compute SHA-256 checksum
Get-FileHash -Algorithm SHA256 $APK

# 4. Install preserving existing app data
adb install -r $APK
```

---

## 6. Repository Hygiene

Never commit to Git:
* Proprietary game files (`.iso`, `.pkg`, `.rap`, `.edat`, `game/`, `dlc/`, `mods/`, `elf/`, `cache/`).
* Locally generated recompiler outputs (`recompiled_101/`, `spu/`, `out/`).
* Compiled binaries (`libdod3.so`, `*.apk`, `*.aab`) or build caches (`build*`, `.gradle/`).
* Local machine configuration or signing secrets (`local.properties`, `keystore.properties`, `*.jks`, `*.keystore`).
