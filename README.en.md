<p align="right">
  <a href="README.md">Español</a> | <b>English</b>
</p>

# PDG3Android — Proyect Drakengard 3 Android (PS3 → Android ARM64)

<p align="center">
  <img src="assets/pdg3android_logo_white_rounded.png" alt="PDG3Android Logo" width="520" />
</p>

> **Project Status:** **Active Development (`v0.6.5`)** — Playable and actively maintained with Vulkan renderer and Android launcher optimizations.  
> **Android Port Creator:** `xGowther2102` · Built upon static recompilation work from [dod3-recomp](https://github.com/soyjxck/dod3-recomp) and [ps3recomp](https://github.com/soyjxck/ps3recomp).

**PDG3Android** is a native Android port of **Drakengard 3 (BLUS31197)** built with **PPU/SPU static recompilation to ARM64** rather than traditional emulation. Original PlayStation 3 executable functions are statically lifted to 64-bit native C++ running on a custom HLE runtime, **native Vulkan**, **SPIR-V**, MP3/PCM audio, and a direct virtual filesystem reading `.iso`, `.pkg`, and mod archives without unpacking.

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

* **Quick Graphics Profiles & Vulkan Tuning:** *Recommended*, *Low* (`480p`, reduced draw distance/foliage LOD + low UE3 geometry/textures), *Medium* (`540p · 30 FPS`), *High*, *Very High*, and *Custom* presets; resolution scaling (`0.5x`, `0.67x` 480p to `2.0x`), draw distance (`0.5x`–`10x`), foliage LOD (`0.4x`–`10x`), **Low UE3 Geometry & Textures** (`DOD3_LOW_QUALITY`, HUD stays crisp), FPS cap (`30`, `60`, Adaptive, Uncapped), V-Sync, FXAA, AF (`1x`–`16x`), shadows (*Off*–*Ultra*), Post-FX, DoF, Motion Blur, combat distortion toggle, **mobile-tuned Vulkan render passes, scoped barriers, faster descriptor updates, depth discard for 2D/Post-FX, and reduced RAM/CPU overhead**, **Mali GPU automatic depth format fallback (`D24S8` / `D32FS8`)**, native PhysX `0xDF90` contact SPU lift, and 60+ FPS timing fixes.
* **Configurable In-Game Performance HUD:** FPS, frame time (`ms`), CPU clock/load, GPU clock/load, RAM usage, and battery temperature with customizable size, position, style, and background opacity.
* **Bilingual Launcher & 4-Step Setup Wizard:** Full English / Spanish UI with unified Serif typography, guiding permissions and strict placement of required `.iso` + `1.01` update `.pkg`, optional `dlc/`, and optional `mods/`, alerting on misplaced files.
* **Hybrid Controls (`Zero` Default Template + Layout Editor):** Custom **`Zero`** action-icon touch template (auto-switches between ground and Dragon flight actions + native on-screen glyphs) alongside *Auto*, *Xbox*, *PS3*, *PS4*, *PS5*, *Switch*; HUD-safe layout + live move/resize editor in launcher and in-game (`✎`); Bluetooth/USB gamepad support (`SDL2` + `gamecontrollerdb.txt`) and Xbox *View* → `SELECT` mapping.
* **Clean Exit to Launcher & Crash Reporting:** Pressing Android Back in-game shows a *Return to Launcher* confirmation overlay that cleanly terminates the isolated `:game` process; unexpected Java or native exits are automatically captured on relaunch with options to **copy to clipboard** or **export `.txt`** into `/sdcard/Drakengard3/logs/`.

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

## Installation Layout

Place game assets directly inside internal storage without unpacking:

```text
/sdcard/Drakengard3/
├── Drakengard 3 (USA) (En,Fr).iso                          ← REQUIRED (decrypted BLUS31197 ISO)
├── UP0082-BLUS31197_00-DOD3PATCH0000000-A0101-V0101-PE.pkg  ← REQUIRED (Official 1.01 Update)
├── dlc/                                                     ← OPTIONAL (Official NPUB31251 .pkg DLCs)
├── mods/                                                    ← OPTIONAL (Optional .pkg / .zip mods & translations)
├── logs/                                                    ← Auto-generated (.txt crash & diagnostic logs)
├── cache/                                                   ← Auto-generated (EBOOT_101.ELF, SPIR-V, PSO)
└── gamedata/                                                ← Auto-generated (Save data)
```

### Spanish Translation (Optional — TraduSquare / Traducciones Vacuno)
* Download the fan translation packages from **[TraduSquare · Drakengard 3](https://tradusquare.es/proyectos/drakengard-3/)**.
* Place the `.pkg` translation files (and `MOVIES.ZIP` if included) inside `/sdcard/Drakengard3/mods/`, or import them from the launcher's **Mods** tab / setup wizard without modifying the base ISO.

---

## Known Issues

* In specific areas or camera angles above 35 FPS on certain graphics presets, parts of the health bar HUD may temporarily flicker (returns to normal when moving away or changing angles; under investigation).
* In ultrawide/widescreen aspect ratios (`20:9` / `21:9`), some HUD elements may appear slightly shifted compared to the original layout; select `16:9` in the launcher if you prefer exact HUD alignment.

---

## Version History

* **`v0.6.5` (Current):**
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
