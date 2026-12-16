<p align="right">
  <a href="CHANGELOG.md">Español</a> | <b>English</b>
</p>

# Version History — PDG3Android

Archive of previous releases of the Android port of *Drakengard 3* (for the current release and project overview, see **[README.en.md](README.en.md)**).

---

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
