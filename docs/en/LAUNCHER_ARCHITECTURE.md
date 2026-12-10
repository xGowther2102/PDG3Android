# Launcher Architecture — PDG3Android

[Leer en Español](../es/ARQUITECTURA_LAUNCHER.md) · [Back to DEVELOPMENT.md](../../DEVELOPMENT.md)

Technical overview of the **PDG3Android** Android frontend, process isolation, storage and configuration management, custom Vulkan driver loading, hybrid input handling, and integration with the native runtime (`libdod3.so`).

---

## 1. Android Process Model

The application separates the launcher UI and native game execution across **two distinct Android processes** configured in [AndroidManifest.xml](../../dod3-recomp-android/android/app/src/main/AndroidManifest.xml):

| Component | Android Process | Responsibility |
| :--- | :--- | :--- |
| `LauncherActivity` | Main (`com.pdg3android.xgowther2102`) | Landscape console UI, file scanning, settings, GPU driver management, trophies, save backups, and OTA update checks. |
| `PadLayoutEditorActivity` | Main | Standalone live touch-layout editor displayed over an in-game HUD safe-zone guide. |
| `Dod3Activity` | Isolated (`:game`, `launchMode="singleTask"`) | Extends `SDLActivity`, loads native libraries (`SDL2` and `dod3`), initializes Vulkan presentation, and hosts in-game overlays. |

### Why the game runs in `:game`
1. **Clean memory and Vulkan teardown:** When exiting back to the launcher, the `:game` process can be terminated cleanly after confirming save completion (`AutoSave`), releasing the entire `VkDevice`/`VkInstance`, pipeline caches, and protected memory pages without destabilizing the launcher.
2. **Driver crash isolation:** If an experimental custom Vulkan driver fails during startup in `:game`, `CrashReporter` and the launcher boot guard remain alive in the main process to detect the incomplete session and automatically fall back to the `System` driver.

---

## 2. Module Map (`com.pdg3android.xgowther2102`)

### UI, Navigation, and Launcher Audio
* `LauncherActivity`: Primary landscape (`sensorLandscape`) activity managing the 6 top-level tabs (`PLAY`, `SETTINGS`, `CONTROLLER`, `TROPHIES`, `FILES`, `INFO`), guided modals (`mSetupOverlay`, `mQuickNewOverlay`), and `Dod3Activity` launch handoff.
* `ConsoleTheme`: Defines visual palettes (`Zero Crimson`, `Sepia Tome`, `Monochrome`), sharp architectural styling primitives (`sharpRect`, `topAccentRect`, `buildIvoryHeader`), and adaptive controller button prompts (`Xbox`, `PlayStation`, `Switch`, `Touch`).
* `LocaleHelper`: Wraps the base `Context` to switch launcher language dynamically (`auto`, `es`, `en`).
* `UiSfxPlayer`: `SoundPool` (`USAGE_GAME`) audio module providing low-latency interface feedback tones across tabs, tiles, and settings controls.
* `MenuBgmPlayer`: Singleton `MediaPlayer` (`USAGE_GAME`, `CONTENT_TYPE_MUSIC`) module supporting seamless loop, fade-in/out playback, or off mode, live volume control, and automatic pause on `onPause()` or before launching `Dod3Activity`.

### Storage and Configuration
* `IniStore`: Atomic read/write manager for `/sdcard/Drakengard3/dod3.ini` (writes to a temporary file before replacing to prevent corruption).
* `LauncherActivity` (VFS & mod scanning): Recursively inventories base files (`.iso`, `1.01` update, cached `EBOOT_101.ELF`), official `/dlc/` packages, and `/mods/` packages, toggling mods cleanly via `.off` markers under `cache/mods_off/`.

### Hybrid Input (Gamepad + Touch Overlay)
* `VirtualPadView`: Renders adaptive on-screen controls over the SDL2 surface with multi-template presets, opacity adjustment, live dragging, and virtual gamepad input forwarding.
* `PadLayoutEditorActivity` & `PadEditorToolbar`: Interactive touch layout repositioning and reset workflow outside or during gameplay.
* `ControllerPreviewView`: Real-time controller/touch layout diagram preview.
* `GamepadUtils` & `GamepadRemapper`: Connected gamepad family detection (`Xbox`, `PlayStation`, `Switch`) and per-button/trigger/Quick-Menu remapping.

### Vulkan Drivers, Diagnostics, Trophies, and Updates
* `DriverManager`: Discovers packaged Vulkan drivers on storage, validates metadata, tracks active selection, and manages Adreno/Turnip runtime flags (`adreno_turbo`, `turnip_sysmem`).
* `DriverRepoClient`: HTTPS client querying compatible driver catalogs (Adreno / Turnip / Mali) and unpacking driver `.zip` archives for `libadrenotools`.
* `CrashReporter`: Captures uncaught Java exceptions and native signals from `:game`, writing consolidated diagnostic reports under `/sdcard/Drakengard3/logs/`.
* `SaveBackupHelper`: Exports and restores save data and trophy progress as portable `.zip` archives via Android SAF.
* `TrophyPackReader`: Parses `TROPHY.TRP` archives alongside saved trophy unlock progress for the Trophies tab and in-game unlock toasts.
* `UpdateChecker`, `ApkFileProvider`, and `MarkdownRenderer`: Check GitHub Releases, render formatted changelog previews, and download/trigger APK updates safely through `FileProvider`.

---

## 3. Startup & Onboarding Flow

```text
onCreate() / onResume()
   │
   ├──► applyThemePalette() + UiSfxPlayer.init() + MenuBgmPlayer.startOrResume()
   ├──► Load /sdcard/Drakengard3/dod3.ini (IniStore)
   └──► Asynchronous scan of /sdcard/Drakengard3/
           │
           ├── Missing storage permission or base files (.iso + 1.01)?
           │      └──► Show 4-Step Setup Wizard (mSetupOverlay)
           │             └── On completion ──► First launch on this version?
           │                                     └──► Quick Settings Modal (mQuickNewOverlay)
           │
           └── Ready and first launch on this version?
                  └──► Show Quick Settings Modal (mQuickNewOverlay)
                         (Menu Music, UI SFX, Theme Palette, Spanish Mod)
```

---

## 4. `LauncherActivity` → `Dod3Activity` Handoff

When launching the game via `launchGame()`:

1. Validates storage permission and confirms both `.iso` and `1.01` update data are available.
2. Pauses `MenuBgmPlayer` and marks session start in `CrashReporter`.
3. Dispatches an `Intent` to `Dod3Activity` carrying active runtime/UI extras:
   * Touch template (`pad_template`), visibility (`pad_visible`), and opacity (`pad_opacity`).
   * Performance overlay config (`fps_hud`, `perf_style`, `perf_pos`, `perf_size`, `perf_bg_opacity`, enabled counters).
   * Selected Vulkan driver metadata (`custom_driver_id`, `custom_driver_dir`, `custom_driver_lib`, `custom_driver_label`) plus Adreno/Turnip tuning flags.
4. `Dod3Activity` exports native environment configuration prior to loading `libSDL2.so` and `libdod3.so`, attaches touch/Quick-Menu/FreeCam HUD layers, and listens to native callbacks for trophy popups and safe save-flushed exit.

---

## 5. Custom Vulkan Driver Pipeline

External GPU drivers work across Java and native C++ (`src/kernel/android_vk_driver.cpp` + `libadrenotools`):

1. `DriverManager` stages driver `.so` files inside app-private executable storage (`noBackupFilesDir`) so `/sdcard/` no-exec restrictions do not block loading.
2. `Dod3Activity` forwards the driver directory and library name before Vulkan initialization.
3. Native `android_vk_driver.cpp` invokes `adrenotools_open_libvulkan` alongside the companion hook libraries (`libhook_impl.so`, `libmain_hook.so`, `libfile_redirect_hook.so`, `libgsl_alloc_hook.so` in `jniLibs/arm64-v8a/`) to redirect Vulkan symbol lookup without root access.
4. If `:game` exits prematurely during driver bring-up, `LauncherActivity` detects the unclosed session marker and reverts to the `System` Vulkan driver automatically.
