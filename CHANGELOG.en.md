<p align="right">
  <a href="CHANGELOG.md">Español</a> | <b>English</b>
</p>

# Version History — PDG3Android

Archive of previous releases of the Android port of *Drakengard 3* (for the current release and project overview, see **[README.en.md](README.en.md)**).

---

* **`v0.7.9`:**
  * **Photo Mode Zero Poses & Branch D Rhythm Guide:** native pose picker from the `CAM` bar with categories (*Combat / Move / Dodge / Damage / Event / Other*), search filter, timeline scrubber, loop, and speed (`0.25x/0.5x/1.0x`), working even while world time is frozen; plus an optional visual rhythm guide for the Final Song (Branch D).
  * **Vulkan Renderer, Frame Generation & Graphics Fixes:** fixed **opaque dark blood squares**, fused **SGSR2** directly into the swapchain, TBDR bandwidth savings, auto-bypass for **Frame Generation** in 2D menus, pause, and Photo Mode (no ghosting), **45 FPS Frame Generation** support, shader/stencil precision fixes, and **10 additional Mali driver repositories**.
  * **Memory, CPU, Controllers & SoC Database:** proactive background memory trimming (fewer LMK kills on **6 GB RAM** devices), CPU/decompression and **ADPF** improvements, **native physical gamepad remapping** preserving analog `L2`/`R2`, quieter logs, and an expanded **29-profile / 85-SoC** database (including Snapdragon G2/G3 handhelds, XRING O1, Dimensity 9400+/9400e/8450/8350, Exynos 1680, Kirin 8020, and Unisoc T820/T760).

* **`v0.7.8`:**
  * **Performance in dense areas & combat:** drastically reduced unnecessary draw calls and trimmed overhead from shadows, vegetation, and heavy effects (major gains in red-door areas and crowded fights).
  * **Frame Generation & Dynamic Resolution:** hardware pacing on **90/120 Hz** displays for smoother cadence, proper dynamic-resolution recovery once performance stabilizes, and live FPS-cap sync.
  * **Stability, RAM & driver compatibility:** roomier compressed-texture cache on **6 GB RAM** devices, improved **Turnip** compatibility on Adreno 6xx/8xx, lower Vulkan RAM usage, fewer CPU wakeups under locked FPS, faster boot, **background update notifications** (outside the app), and recalibrated recommended presets in the Launcher (with a highlighted 5-second startup notice and credits).

* **`v0.7.7`:**
  * **Mobile texture compression (ETC2) & lower RAM usage:** on GPUs without native BC texture support (Mali/Immortalis and stock Adreno drivers), textures are converted to mobile compressed storage with a local cache instead of staying uncompressed, lowering RAM usage and bandwidth.
  * **Active OOM / low-memory crash defense:** dynamic Vulkan memory handling and Android memory-pressure response to release buffers and reduce crashes on memory-constrained devices.
  * **Automatic driver & renderer recovery:** 2-stage fallback that automatically reverts to the system driver or boots into temporary safe mode (without modifying `dod3.ini`) if a custom driver or setting fails on launch.
  * **Graphics fixes & mobile Vulkan optimizations:** fixed startup crashes on older **Mali (`r32p1`)** GPUs, fixed **white-square particle glitches**, mobile TBDR optimizations, and expanded **Turnip Vulkan 1.4** compatibility.
  * **Pacing, thermals & audio:** improved frame pacing on **90/120 Hz** displays, RAM-only stepped **Thermal Guard** (without overwriting `dod3.ini`), automatic audio cleanup when returning from background, and filtered false freeze reports during loading screens.
  * **Launcher & Quick Menu:** fixed SD-card folder picker crash, reliable live Quick Menu updates (Hz, HDR, PostFX, and restart indicators), Launcher ↔ Game sync, and unified diagnostic `.zip` export.

* **`v0.7.6`:**
  * **Frame Generation, HDR10 & SMAA:** 3 selectable modes (*Performance*, *Balanced*, and *Quality*) compatible with Stock and Turnip drivers (auto-bypass during movies and rhythm sequences), **HDR10** support on compatible displays, **SMAA** anti-aliasing, and improved ultrawide cinematic framing.
  * **Controls & Mobile Experience:** optional floating left stick, gyro support, haptic rumble, display refresh rate (**Hz**) selector, and automatic **AudioFocus** handling.
  * **Custom Game Folder & External SD Card:** selectable base game folder (including external SD storage) from the setup wizard or the *Files* tab.
  * **1-Click `.zip` Log Export:** save a clean diagnostic log bundle directly using the system file picker.
  * **Upgraded GPU Driver Catalog:** automatic GPU detection to recommend compatible repositories and experimental support added for **Samsung Xclipse** GPUs (alongside Adreno and Mali).
  * **Updated Profiles & Glossary:** additional device profiles in *Graphics Auto-Checker* and an expanded **50-entry Glossary** (ES/EN).
  * **Performance & Stability:** additional ARM64/Vulkan optimizations, faster startup, smaller APK size, vegetation (Ch. 3) / Dynamic Resolution fixes, Mali compatibility improvements, and safer savedata and trophy writes.

* **`v0.7.5`:**
  * **Vulkan Graphics & Smoothness:** reduced wait times and fewer hitches during shader compilation on Turnip, along with shadow, color, and frame-pacing improvements.
  * **Touch Camera, Background Power Saving & Audio:** free **Touch Camera (`0.40×–2.50×`)** dragging the right side of the screen, automatic **Adreno Turbo** release on background, and lower audio latency in **Final D Mode**.
  * **Performance & Diagnostics:** general ARM64 CPU/GPU optimizations, improved Turnip driver detection and compatibility, and automatic GPU hang logging.

* **`v0.7.4` / `v0.7.4.1`:**
  * **Quick Menu & Adreno 8xx Compatibility:** live **`GRAPHICS`** tab + opacity/side + 1-click restart (`↻`), ultrawide cinematic cropping (`>16:9`), controller sensor filter (`Razer`/`Xbox`/`PS`), **SHA-256** OTA verification, **14 GPU driver repos**, Adreno 8xx compatibility fixes, and full device summary in logs.

* **`v0.7.1`:**
  * **Physics, Crates & Enemy Drops Fix:** restored proper gravity, breakable crate destruction, and item/material drops from enemies and props.
  * **Red-Door Freezes & General Stability:** fixed VFS interrupted-read (`EINTR`) stalls, properly unarmed memory write-watch pages on evicted textures and freed memory, and removed blocking waits during Vulkan surface recovery and pipeline cache saving.
  * **Touch Triggers (`L2` / `R2`) & USB-C Controllers:** fixed on-screen `L2` and `R2` triggers across all touch templates (weapon switching) and disabled Android HIDAPI override so USB-C controllers like **Razer Kishi V2** work in-game just like in the launcher.
  * **Arena Floor/Wall Visibility in Combat (e.g. Cerberus):** fixed mobile Vulkan non-precise occlusion query handling so ground and wall geometry no longer gets falsely hidden mid-fight.
  * **Spanish Translation Without Official DLCs:** added two-pass VFS mounting to skip DLC translation folders when the matching official DLCs are not installed, preventing startup/level crashes.
  * **Vulkan Stability (Including Adreno 840):** added monotonic fence-ring tracking, safe handling on failed submits/presents, shader `SignedZeroInfNanPreserve` support, and automatic freeze watchdog diagnostics in `dod3.log`.

* **`v0.7.0`:**
  * **ARMv8.0-A Stability & Native ARM64 Performance:**
    * Enforced strict **ARMv8.0-A** ISA compatibility, eliminating `SIGILL` crashes on older ARM64 devices without LSE/ARMv8.1+ instructions.
    * Expanded native ARM64 recompiled coverage to **799 hooked functions** (`2048` slot capacity) while preserving Android particle and physics optimizations.
    * Compiled **7 SPU tasks as NEON-vectorized regions** and enabled all **7 MultiStream DSP audio hooks** with ARM64 FPCR rounding mode.
    * **RSX FIFO Fast-Path:** added support for `0x1EFC`–`0x1F7C` incrementing transform-constant bursts, contiguous `1 MiB` IO page dispatch, and optimized NOP skipping to cut CPU overhead in dense scenes; trimmed Vulkan VS constant buffer sizing.
    * Reduced CPU overhead (futex-backed `lwmutex`, SPU `GETLLAR` backoff, idle load polling, tuned timer slack, and transposed MP3 tables) alongside smoother **60 FPS** vertical camera pitch.
  * **Horizontal Launcher Redesign, Audio & Customization:**
    * New horizontal launcher layout with top navigation (*Play*, *Settings*, *Controller*, *Trophies*, *Files*, *Info*), HD artwork cards, and clear non-technical descriptions.
    * **3 color palettes** (*Zero Crimson*, *Sepia Tome*, *Monochrome*), selectable **launcher typography** (preventing system font overrides), and a switchable **app icon** (*PDG3Android Logo* / *Zero & Mikhail*) with automatic launcher restart.
    * **Original dark choral menu music** (*Seamless Loop*, *Fade In/Out*, and volume slider) plus **UI feedback sound effects** (`SoundPool`), keeping continuous playback across theme/font/language/icon changes and cleanly releasing when launching the game.
    * First-run **What's New & Quick Setup** overlay + interactive **Info** summary modal, and refreshed **Info** hub (architecture, credits, legal notice, *Recompa.app* / *Android Ports* portals, and voluntary *Ko-fi* & *PayPal* support links).
  * **Controllers, HUD & In-Game QoL:**
    * Custom **physical gamepad button remapping**, on-screen/in-game glyph styles (*Xbox*, *PlayStation*, *Switch*, *Auto*, and *Zero*), and per-trophy progress display.
    * Smart placement of top utility buttons (**`PAD` / `✎` / `CAM`**) to avoid overlapping the performance HUD in left, center, or right alignments, plus real **frametime (`ms`)** readout on the HUD.

* **`v0.6.9`:**
  * **ARM64 Core, Native TLS & SPU/SIMD Acceleration:** hidden symbol visibility (`-fvisibility=hidden` / `-Wl,-Bsymbolic`) with native ELF TLS on Android 10+ (`API 29+`), `-O3` + LSE/CRC tuning for SPU/runtime, ARM64 NEON vector paths for `spu_fc*` / `spu_shufb` and math/particle loops, native `msdsp` audio hooks, and expanded native ARM64 routine acceleration.
  * **Mobile Vulkan & Shader Pipeline Upgrades:** lock-free parallel PSO builds across 4 worker threads with single-flight SPIR-V deduplication, full `RegisterPerformancePasses()` optimization by default for Qualcomm Stock QGL compatibility, per-slot persistent descriptor-set cache, direct split VS constant staging, TBDR barrier narrowing + upload hoisting, `16 MiB` staging chunks / `8,192` descriptor slots, and fused FSR 1.0 `RCAS` + `preTransform` across both `16:9` and ultrawide screens.
  * **Faster Loading & Smoother Cutscenes/Combat:** virtual-first Android VFS lookups with buffered streams, O(1) `vm_watch_write_gen()` plus streaming Bink plane bypass to eliminate page-fault spikes on cutscene start, Android soft particle budget (`DOD3_PARTICLE_CAP`) for long combos, breakable crate/chest debris scaling while keeping cleanup intact, dynamic NPC LOD, O(1) FreeCam actor lookup, and SpeedTree light-relevance filtering.

* **`v0.6.8`:**
  * **Higher ARM64 Performance & Combat Stability:** native ARM64 execution and Android build optimizations for higher combat FPS and steadier frame times, alongside high-framerate gameplay accuracy above 30/60+ FPS (Intoner gauge drain and dragon homing projectile expiry).
  * **AMD FSR 1.0 Upscaling & Mobile Vulkan Optimizations:** added **AMD FSR 1.0 (`EASU + RCAS`)** and **Sharpen-Only (`RCAS`)** modes with tunable sharpness (`0.3`–`0.9`), `VK_DYNAMIC_STATE_DEPTH_BOUNDS`, scoped snapshot barriers (`RSX_SNAPSHOT_SCOPED_BARRIERS`), lock-free shader compilation outside pipeline locks, and non-blocking PSO cache saves.
  * **New `6 GB / Low-End` Preset & Physics/Particle Scaling:** dedicated quick profile (`0.5x · 30 FPS`, reduced RAM/GPU caches with launcher auto-hint for 6 GB / Mali / low-end devices), dynamic `MaxPhysicsSubsteps` clamping, particle LOD scaling, and `UpdateWind` skip on low profiles.
  * **Photo Mode (`CAM`) & Gamepad Combos:** on-screen `CAM` button with a collapsible floating Photo Mode bar (*Freeze*, *HUD*, *Slomo*, *FOV*, *TP*, *Hide UI*, *Exit*), contextual controls legend, gamepad chords (`SELECT + R3/L3/D-Pad/Start`), and direct FreeCam shortcuts.
  * **Script Package Mods (`SQEX03GAME.XXX`), JP DLC Undub, Ultrawide HUD & Android Stability:** in-memory script patching compatible with mods and fan translations replacing `SQEX03GAME.XXX` while keeping in-game Settings pages, **JP DLC Undub** support/detection, improved ultrawide (`20:9` / `21:9`) HUD marker projection, and manifest config-change hardening to prevent unnecessary Activity restarts.

* **`v0.6.6`:**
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

---

*For `v0.6.5` and earlier releases, see the full changelog in **[Releases](../../releases)**.*
