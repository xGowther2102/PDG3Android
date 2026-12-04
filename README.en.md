<p align="right">
  <a href="README.md">Español</a> | <b>English</b>
</p>

# PDG3Android — Proyect Drakengard 3 Android (PS3 → Android ARM64)

<p align="center">
  <img src="assets/pdg3android_logo_white_rounded.png" alt="PDG3Android Logo" width="520" />
</p>

> **Current Version:** `v0.6.6` · **Android Port Creator:** `xGowther2102`  
> Built upon static recompilation work from [dod3-recomp](https://github.com/soyjxck/dod3-recomp) and [ps3recomp](https://github.com/soyjxck/ps3recomp).

**PDG3Android** is a native Android port of **Drakengard 3 (BLUS31197)** built with **PPU/SPU static recompilation to ARM64** rather than traditional emulation. Original PlayStation 3 executable functions are statically lifted to 64-bit native C++ running on a custom HLE runtime, **native Vulkan**, **SPIR-V**, MP3/PCM audio, and a direct virtual filesystem reading `.iso`, `.pkg`, and mod archives without unpacking.

---

## Legal Disclaimer

**PDG3Android** is an independent, non-commercial project created for technical and preservation purposes. It is not affiliated with, endorsed by, or associated with **Square Enix**, **Access Games**, or **Sony Interactive Entertainment**. All trademarks, names, and copyrights belong to their respective owners.

* This repository and its release APKs **contain no copyrighted game assets**: no `.iso` images, original console binaries (`EBOOT`), `.pkg` files, keys, textures, audio, or video files are included.
* Running this port requires supplying your own **legally obtained backup copy** of *Drakengard 3* (USA `BLUS31197`) and its official `1.01` update.
* No support or links are provided for obtaining copyrighted files or unauthorized copies.

---

## Project Status

**Current Version:** `v0.6.6` — **Active Development (Playable)**

| Component | Status | Notes |
| :--- | :--- | :--- |
| ARM64 Native Core & Vulkan Renderer (Stock) | Working | Playable on **Adreno**, **Mali**, and **PowerVR**; parallel shader optimization & persistent cache. |
| Audio, VFS, DLCs, Mods & Fan Translations | Working | Direct reading without unpacking and per-package management in launcher. |
| Touch Controls, Gamepads, Quick Menu, Trophies & `.zip` Backups | Working | `Zero` layout, live layout editor, in-game quick settings, and portable backups. |
| `Drivers GPU (Exp.)` (Adreno Turnip / Mali PanVK) | Experimental | SoC/Android/driver-dependent; includes automatic fallback to Stock driver. |
| `Experimental Cheats` | Experimental | Separated from stable core cheats inside the *Cheats* tab. |
| Ultrawide Aspect Ratios (`20:9` / `21:9`) | Partial | Minor HUD offset on some elements (`16:9` keeps original alignment). |

---

## General Stack & Base Repositories

### Core Architecture & Tooling
* **PPU / SPU Static Recompilation to ARM64:** static translation of PS3 executables to native C++ running directly on CPU without JIT overhead.
* **Native Vulkan Renderer + SPIR-V + PSO Cache:** persistent shader/pipeline cache, descriptor set caching, and post-processing passes.
* **Direct Virtual Filesystem (VFS):** on-the-fly reading from decrypted ISO, `1.01` update `.pkg`, DLC `.pkg` packs, and `.pkg` / `.zip` mods inside `/sdcard/Drakengard3/`.
* **Hybrid SDL2 Input + Touch Templates:** Bluetooth/USB controller support backed by `gamecontrollerdb.txt` and adaptive touch layouts.
* **Android Build Toolchain (`arm64-v8a`):** Android NDK (Clang/LLVM), CMake, Ninja, and Gradle with `:game` process isolation and crash/diagnostic export.

### Base Repositories & Technical Credits
* **★ [dod3-recomp](https://github.com/soyjxck/dod3-recomp) *(Main Repository)*:** Drakengard 3 static lifting, Unreal Engine 3 patches, and base launcher.
* **[ps3recomp (Main Runtime Fork)](https://github.com/soyjxck/ps3recomp):** HLE LV2 syscalls, virtual filesystem, audio, and Vulkan / SPIR-V backend.
* **[ps3recomp (Original Project — `sp00nznet`)](https://github.com/sp00nznet/ps3recomp):** foundational PlayStation 3 static recompilation architecture.
* **[SDL2](https://github.com/libsdl-org/SDL):** Android multimedia layer for windowing, input, and controller plumbing.
* **[SDL_GameControllerDB](https://github.com/mdqinc/SDL_GameControllerDB):** community mapping database for Xbox, PlayStation, Switch, and DirectInput controllers on Android.
* **[glslang · SPIRV-Tools · SPIRV-Cross](https://github.com/KhronosGroup/glslang):** RSX/HLSL shader translation and SPIR-V optimization for Vulkan.
* **[ps3libraries](https://github.com/ps3dev/ps3libraries):** reference libraries from the PS3 homebrew ecosystem.
* **[minimp3](https://github.com/lieff/minimp3) & zlib:** MP3 audio decoding and native EdgeZlib decompression.
* **[libadrenotools](https://github.com/bylaws/libadrenotools):** dynamic loading of custom Vulkan GPU drivers on Android (Adreno Turnip / Qualcomm and Mali PanVK in experimental mode).

### Honorable Mention
* **[TraduSquare](https://tradusquare.es/proyectos/drakengard-3/) & Traducciones Vacuno:** special credit for their Spanish fan translation of *Drakengard 3* (main story, menus, DLC chapters, and subtitled cinematics), supported optionally through `/sdcard/Drakengard3/mods/`.

---

## Screenshots

| Launcher (`v0.6.4`) | In-Game (HUD & Touch Controls) |
| :---: | :---: |
| ![PDG3Android Launcher](docs/screenshots/launcher.png) | ![Drakengard 3 In-Game](docs/screenshots/in_game.jpg) |

| Step-by-Step Setup Wizard | Project & Protagonist Info |
| :---: | :---: |
| ![Setup Wizard](docs/screenshots/setup_wizard.png) | ![Info Tab](docs/screenshots/info.png) |

<p align="center">
  <b>Return to Launcher Overlay on Back Press</b><br />
  <img src="docs/screenshots/exit_overlay.png" alt="Exit Overlay" width="540" />
</p>

---

## Key Features

* **Quick Graphics Profiles & Vulkan Tuning:** *Recommended*, *Low* (`480p`, reduced draw distance/foliage LOD + low UE3 geometry/textures), *Medium* (`540p · 30 FPS`), *High*, *Very High*, and *Custom* presets; resolution scaling (`0.5x`, `0.67x` 480p to `2.0x`), draw distance (`0.5x`–`10x`), foliage LOD (`0.4x`–`10x`), **Low UE3 Geometry & Textures** (`DOD3_LOW_QUALITY`, HUD stays crisp), FPS cap (`30`, `60`, Adaptive, Uncapped), V-Sync, FXAA, AF (`1x`–`16x`), shadows (*Off*–*Ultra*), Post-FX, DoF, Motion Blur, combat distortion toggle, **`Sync Shader Compile` (`RSX_ASYNC_SHADERS=0`)** option in *System*, **Low Latency Mode (`OneFrameThreadLag=0`)**, **parallel SPIR-V shader optimization with persistent on-disk cache across APK updates, automatic background PSO cache save, mobile-tuned Vulkan render passes, Vulkan memory/render-target leak fixes, `R8_UNORM → RGBA8` expansion, Turnip barrier fixes, `preTransform` rotation fix, HUD health-bar flicker fix above 35 FPS, Mali / PowerVR sampler & depth format fallbacks**, audio QoS pacing, native PhysX `0xDF90` contact SPU lift, and 60+ FPS dragon camera/timing fixes.
* **Configurable In-Game Performance HUD, Quick Menu & EBOOT 1.01 Tools:** FPS, frame time (`ms`), CPU clock/load, GPU clock/load, RAM usage, and battery temperature with customizable size, position, style, and background opacity, plus a refreshed Material Dark **In-Game Quick Menu** (via Back) for live toggles (FPS, FOV, AF, blood, Post-FX/DoF/Motion Blur, **Low Latency Mode**, core cheats, Perf HUD, and touch controls), a **save-busy exit guard**, and **[NEW - EXPERIMENTAL] EBOOT 1.01 Tools** (UE3 console bridge with **FreeCam** on/off, **Show HUD**, **Pause**, **FreezeAll**, **Slomo 0.5x**, **Wireframe**, **Stat FPS / Stat Unit**, **Commands** reference, custom input, and **Reset All**).
* **Bilingual Launcher & 4-Step Setup Wizard:** Full English / Spanish UI with refreshed Material Dark components and unified Serif typography, guiding permissions and strict placement of required `.iso` + `1.01` update `.pkg`, optional `dlc/`, and optional `mods/`, alerting on misplaced files.
* **PS3 Trophies (`NPWR04682`) & Portable `.zip` Save Backups:** Launcher **Trophy Viewer** (`TROPHY.TRP`, with fixed scrolling for unlocked trophies) and in-game PNG trophy unlock toast notifications; plus **portable `.zip` save & trophy backup/restore (Android ↔ PC)** in *Files* with automatic pre-import backups (`backups/`) and `:game`-running protection.
* **[NEW - EXPERIMENTAL] Custom Vulkan GPU Drivers (`Drivers GPU (Exp.)`):** Dedicated sidebar tab clearly marked as experimental and powered by `libadrenotools`, supporting local `.zip` driver imports and an **online auto-installer** pulling from community repositories for **Adreno (Turnip / Gen8 / Qualcomm)** and **Mali / Immortalis (PanVK)**, with ELF64/API validation, per-driver shader/pipeline cache, **Adreno Turbo Mode (Exp.)**, **Turnip Sysmem Mode (`TU_DEBUG=sysmem`)** to avoid black flickering in Turnip GMEM, and **automatic Stock driver fallback** if boot fails.
* **[NEW - EXPERIMENTAL] Experimental Cheats:** The *Cheats* tab now cleanly separates stable **Core Cheats** from a dedicated **Experimental Cheats** section.
* **Hybrid Controls (`Zero` Default Template + Layout Editor):** Custom **`Zero`** action-icon touch template (auto-switches between ground and Dragon flight actions + native on-screen glyphs) alongside *Auto*, *Xbox*, *PS3*, *PS4*, *PS5*, *Switch*; HUD-safe layout + live move/resize editor in launcher and in-game (`✎`); Bluetooth/USB gamepad support (`SDL2` + `gamecontrollerdb.txt`) and Xbox *View* → `SELECT` mapping.
* **Clean Exit to Launcher & Crash Reporting:** Pressing Android Back in-game shows a *Return to Launcher* confirmation overlay that cleanly terminates the isolated `:game` process; unexpected Java or native exits are automatically captured on relaunch with options to **copy to clipboard** or **export `.txt`** into `/sdcard/Drakengard3/logs/`.

> [!WARNING]
> **Experimental Zone (`Drivers GPU (Exp.)` & `Experimental Cheats`):** these features are experimental and depend on your SoC, Android API level, and selected Vulkan driver. If Turnip shows black flickering in GMEM, enable **`Turnip Sysmem Mode`**; if a custom driver fails on boot, the launcher automatically reverts to **Stock**.

---

## Requirements
* Android **8.0** or higher (`API 26+`, **`arm64-v8a`**) with **Vulkan 1.1+** GPU and **6 GB RAM** (8 GB recommended).
* **Minimum SoC (`Low` preset · 480p):** **Snapdragon 865 / 870** or **MediaTek Dimensity 8100** (or equivalent).
* **Recommended SoC (stable 540p–720p):** **Snapdragon 8+ Gen 1 / 8 Gen 2** or **MediaTek Dimensity 9200** or newer.
* ~17 GB free storage for base ISO + Update 1.01 (~35 GB recommended with all 20 DLCs and optional mods).

### Tested Devices
* **POCO F3** — Tested and verified.
* **POCO F8 Pro** — Tested and verified.

---

## Installation

1. Download and install the latest APK from **[Releases](../../releases/latest)** (updates can be installed in place without uninstalling or losing saves).
2. Launch **PDG3Android** and follow the **built-in setup wizard** to grant storage permission and link your own legally obtained game backup (USA `BLUS31197`) and its `1.01` update under `/sdcard/Drakengard3/`.
3. Optional DLCs or mods (such as the Spanish fan translation by **[TraduSquare](https://tradusquare.es/proyectos/drakengard-3/)**) can be imported directly from the wizard or launcher tabs.
4. Pick a graphics profile suited to your device and press **Play**.

---

## Known Issues

* In ultrawide/widescreen aspect ratios (`20:9` / `21:9`), some HUD elements may appear slightly shifted compared to the original layout; select `16:9` in the launcher if you prefer exact HUD alignment.
* **Custom GPU Drivers (`Drivers GPU (Exp.)`)** and **Experimental Cheats** are experimental features whose stability depends on your SoC, Android API level, and selected Vulkan driver: if a Turnip driver shows visual flickering in GMEM, enable **`Turnip Sysmem Mode`**; if a driver fails to boot, the launcher automatically reverts to the Stock driver.

---

## Version History

* **`v0.6.6` (Current):**
  * **Less Shader Stutter & Persistent Cache:** lock-free parallel SPIR-V shader optimization, deduplicated pipeline render states, on-disk shader cache preserved across APK updates, and automatic Vulkan pipeline cache saving when moving the app to background.
  * **Faster CPU/SPU & Smoother Audio:** ARM64 SPU fast-path optimizations, Android-tuned garbage-collection threads, and audio thread QoS + clock pacing to prevent audio dropouts during heavy battles.
  * **Lower Input Lag & Dragon Camera Fix:** new **Low Latency Mode** (`OneFrameThreadLag=0`), faster controller polling on Android, zero forced deadzone on virtual touch sticks, lighter touch stick redraws, and 60+ FPS camera speed fix while riding the dragon.
  * **[NEW - EXPERIMENTAL] EBOOT 1.01 Tools in Quick Menu:** built-in UE3 console bridge with one-tap shortcuts for **FreeCam** (enter & exit cleanly), hide **HUD**, **Pause**, **FreezeAll**, **Slomo 0.5x**, **Wireframe**, **Stat FPS / Stat Unit**, a built-in **Commands** reference list, and **Reset All**.
  * **UI Refresh, Trophies Fix & Vulkan Stability:** refreshed Material Dark buttons, sliders, and dialogs, fixed scrolling in the unlocked trophies dialog, and fixed Vulkan memory/framebuffer leaks plus extended sampler/format checks for Adreno, Mali, and PowerVR GPUs.
* **`v0.6.5.1`:**
  * **Vulkan Visual & Stability Fixes (Stock & Turnip):** fixed HUD health-bar flickering above 35 FPS, added `R8_UNORM → RGBA8` expansion for crisp fonts/text and shadows on Qualcomm Adreno Stock drivers, fixed `preTransform` rotation, added strict render-pass dependencies and upload barriers for Mesa Turnip, and added a `Sync Shader Compile` toggle in *System*.
  * **[NEW - EXPERIMENTAL] `Drivers GPU (Exp.)` Tab & Online Auto-Installer:** experimental custom Vulkan driver support via `libadrenotools` (local `.zip` + online catalog for **Adreno 6xx/7xx/8xx** and **Mali/Immortalis PanVK**), **Adreno Turbo Mode**, **Turnip Sysmem Mode (`TU_DEBUG=sysmem`)**, per-driver shader/pipeline cache, and boot crash guard with automatic Stock fallback.
  * **In-Game Quick Menu & Safe Exit:** live settings overlay from the **Back** menu (FPS, FOV, AF, blood, Post-FX/DoF/Motion Blur, cheats, Perf HUD, and touch controls) plus save-busy wait before terminating `:game`.
  * **PS3 Trophies (`NPWR04682`) & Portable `.zip` Save Backups:** built-in `TROPHY.TRP` viewer, in-game PNG trophy unlock toast notifications, and Android ↔ PC `.zip` backup/restore in *Files* with automatic pre-import backups in `backups/`.
  * **[NEW - EXPERIMENTAL] Reorganized Cheats (Core + Experimental):** clearly separates stable **Core Cheats** from the new **Experimental Cheats** section.
* **`v0.6.5`:**
  * **Major Mobile GPU Performance & Stability Boost (Adreno & Mali):** streamlined the Vulkan backend to cut mid-frame render pass splits, redundant barriers, memory reloads, and per-frame CPU overhead.
  * **Lower RAM Usage & Less Thermal Throttling:** removed unnecessary CPU busy-wait pacing loops and tuned Android memory buffer limits.
  * **Sharper `High` & `Very High` Visuals:** fixed default Android post-processing behavior and tuned graphics presets to prevent pixelated textures or blurry text at higher internal resolutions.
  * **Extra Low/Medium Performance Tuning:** trimmed expensive secondary engine effects (secondary lighting, complex shadows, and skinned motion blur) while preserving visual clarity.
* **`v0.6.4`:**
  * **`Zero` Action Touch Icons & Layout Editor:** New default action-icon template with automatic ground/Dragon-flight icon switching, matching native button prompts, HUD-safe button placement, and a move/resize editor accessible from the launcher and live in-game (`✎`).
  * **`Low` / `Medium` Presets & Low UE3 Mode:** Updated *Low* preset at `480p` (`0.67x`) with `0.7x` draw distance, `0.6x` foliage LOD, and reduced UE3 mesh/texture detail while keeping the HUD crisp (`DOD3_LOW_QUALITY`); recalibrated *Medium* (`540p · 30 FPS`) for mid/upper-mid tier devices.
  * **Upstream `dod3-recomp v0.6.1` & `ps3recomp` Ports:** Vulkan scene-feedback copy optimizations (`RSX_SNAPSHOT_*`), natively lifted `spu_0020` PhysX `0xDF90` contact function to eliminate SPU interpreter overhead in battles, and 60+ FPS timing fixes (`camera_push` and `text_reveal`).
  * **Mali Compatibility & Bilingual Launcher:** Automatic `D24S8` / `D32FS8` depth-stencil format fallback for **Mali** GPUs, full English/Spanish launcher localization, and unified Serif typography.
* **`v0.6.3`:**
  * Dedicated on-screen thumbstick click buttons (`L3` / `R3` or `LS` / `RS`) alongside the combined toggle button.
  * Native Android Game Mode integration (`isGame`, `GameManager`, and ADPF performance hints on the main game thread) to signal sustained gaming performance to the OS.
* **`v0.6.2`:**
  * Stability and compatibility fixes for Android 17 and Adreno 830 (`POCO F8 Pro`), plus responsive crash report dialogs.
  * Built-in GitHub Releases updater with startup alert, changelog notes (**What's New**), and direct in-app APK download/install.
  * Virtual/phantom controller filtering (`uinput-xiaomi`, etc.), controller button glyphs on Android, and touch cutscene-skip prevention.
  * Combat performance upgrades: async shader worker threads, async Vulkan pipeline cache writes, `MAILBOX` presentation, ADPF hints, and particle/explosion scaling.

---

## Build & Development Guide

Technical build instructions (NDK cross-compilation for `libdod3.so`, `Debug` vs signed `Release` APKs, and repository layout) are documented in **[DEVELOPMENT.md](DEVELOPMENT.md)**.
