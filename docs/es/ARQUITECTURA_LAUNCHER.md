# Arquitectura del Launcher — PDG3Android

[Read in English](../en/LAUNCHER_ARCHITECTURE.md) · [Volver a DEVELOPMENT.md](../../DEVELOPMENT.md)

Documentación técnica sobre cómo opera el frontend Android de **PDG3Android**, su separación de procesos, manejo de almacenamiento y configuración, carga de drivers Vulkan experimentales, entrada híbrida y comunicación con el motor nativo (`libdod3.so`).

---

## 1. Modelo de procesos en Android

La aplicación separa explícitamente la interfaz del launcher y la ejecución del juego en **dos procesos distintos** declarados en [AndroidManifest.xml](../../dod3-recomp-android/android/app/src/main/AndroidManifest.xml):

| Componente | Proceso Android | Responsabilidad |
| :--- | :--- | :--- |
| `LauncherActivity` | Principal (`com.pdg3android.xgowther2102`) | Interfaz horizontal estilo consola, escaneo de archivos, configuración, drivers GPU, trofeos, respaldos y actualizaciones. |
| `PadLayoutEditorActivity` | Principal | Editor visual independiente del layout de botones táctiles sobre una guía de zonas seguras del HUD. |
| `Dod3Activity` | Aislado (`:game`, `launchMode="singleTask"`) | Extiende `SDLActivity`, carga las bibliotecas nativas (`SDL2` y `dod3`), levanta el backend Vulkan y dibuja las superposiciones en partida. |

### Por qué el juego corre en `:game`
1. **Limpieza total de memoria y Vulkan:** Al salir al launcher (`Salir al launcher`) o al finalizar una sesión, el proceso `:game` puede cerrarse por completo tras confirmar el guardado (`AutoSave`), liberando el contexto `VkDevice`/`VkInstance`, cachés de pipelines y páginas protegidas sin afectar al launcher ni requerir reiniciar Android.
2. **Aislamiento ante fallos de driver:** Si un driver Vulkan personalizado falla durante la inicialización en `:game`, `CrashReporter` y el guardia de arranque en `LauncherActivity` permanecen vivos para detectar el fallo y revertir automáticamente al driver `System`.

---

## 2. Mapa de módulos (`com.pdg3android.xgowther2102`)

### Interfaz, navegación y audio del launcher
* `LauncherActivity`: Actividad principal horizontal (`sensorLandscape`). Organiza las 6 pestañas principales (`JUGAR`, `AJUSTES`, `MANDO`, `TROFEOS`, `ARCHIVOS`, `INFO`), los superpuestos modales (`mSetupOverlay` y `mQuickNewOverlay`) y el lanzamiento hacia `Dod3Activity`.
* `ConsoleTheme`: Define las paletas visuales (`Carmesí Zero`, `Libro de Ramas`, `Monocromo`), primitivas de diseño recto (`sharpRect`, `topAccentRect`, `buildIvoryHeader`) y leyendas adaptables según el mando detectado (`Xbox`, `PlayStation`, `Switch` o `Táctil`).
* `LocaleHelper`: Envuelve el `Context` base para alternar el idioma de la interfaz del launcher (`auto`, `es`, `en`).
* `UiSfxPlayer`: Módulo basado en `SoundPool` (`USAGE_GAME`) para tonos de respuesta inmediatos al navegar pestañas, mosaicos y controles.
* `MenuBgmPlayer`: Módulo singleton basado en `MediaPlayer` (`USAGE_GAME`, `CONTENT_TYPE_MUSIC`) con cambio en vivo entre loop continuo, versión con entrada/salida gradual o apagado, control de volumen y pausa automática en `onPause()` o al iniciar `Dod3Activity`.

### Configuración y archivos en almacenamiento
* `IniStore`: Lectura y escritura atómica sobre `/sdcard/Drakengard3/dod3.ini` (escribe archivo temporal y renombra para evitar corrupción ante cierres inesperados).
* `LauncherActivity` (escaneo VFS y mods): Clasifica recursivamente archivos base (`.iso`, parche `1.01`, caché `EBOOT_101.ELF`), DLCs oficiales en `/dlc/` y mods en `/mods/`, controlando activación/desactivación mediante banderas `.off` en `cache/mods_off/`.

### Entrada híbrida (mando físico + controles táctiles)
* `VirtualPadView`: Capa táctil superpuesta sobre el canvas SDL2 con soporte de múltiples plantillas, opacidad, arrastre en vivo y mapeo directo hacia eventos de mando virtual.
* `PadLayoutEditorActivity` y `PadEditorToolbar`: Herramienta para mover, escalar y restablecer posiciones táctiles fuera o dentro de partida.
* `ControllerPreviewView`: Diagrama interactivo de mando/controles con vista previa en tiempo real.
* `GamepadUtils` y `GamepadRemapper`: Detección de familia de control conectado (`Xbox`, `PlayStation`, `Switch`), normalización y personalización de mapeo por botón/eje para juego y Menú Rápido.

### Drivers Vulkan, diagnósticos, trofeos y actualizaciones
* `DriverManager`: Escanea paquetes de drivers en almacenamiento, valida metadatos (`meta.json` / `.so`), gestiona el driver seleccionado y aplica flags experimentales (`adreno_turbo`, `turnip_sysmem`).
* `DriverRepoClient`: Cliente HTTPS que consulta catálogos compatibles (Adreno / Turnip / Mali), descarga paquetes `.zip` e instala los archivos listos para `libadrenotools`.
* `CrashReporter`: Instala manejadores de excepciones no capturadas en Java y captura señales nativas del proceso `:game`, exportando reportes consolidados a `/sdcard/Drakengard3/logs/`.
* `SaveBackupHelper`: Empaqueta y restaura mediante archivos `.zip` (SAF) las partidas guardadas y datos de trofeos.
* `TrophyPackReader`: Lee `TROPHY.TRP` (contenedores locales y título/íconos/descripciones) junto con el progreso almacenado para mostrar trofeos desbloqueados y notificaciones en partida.
* `UpdateChecker`, `ApkFileProvider` y `MarkdownRenderer`: Verifican nuevas versiones en GitHub Releases, renderizan notas en Markdown y descargan/invocan el instalador de Android de forma segura con `FileProvider`.

---

## 3. Flujo de arranque y configuración guiada

```text
onCreate() / onResume()
   │
   ├──► applyThemePalette() + UiSfxPlayer.init() + MenuBgmPlayer.startOrResume()
   ├──► Carga /sdcard/Drakengard3/dod3.ini (IniStore)
   └──► Escaneo asíncrono de /sdcard/Drakengard3/
           │
           ├── ¿Faltan permisos o archivos base (.iso + 1.01)?
           │      └──► Muestra Guía rápida en 4 pasos (mSetupOverlay)
           │             └── Al finalizar ──► ¿Primera vez en esta versión?
           │                                   └──► Cuadro de Ajustes Rápidos (mQuickNewOverlay)
           │
           └── ¿Todo listo y primera vez en esta versión?
                  └──► Cuadro de Ajustes Rápidos (mQuickNewOverlay)
                         (Música, SFX, Paleta visual y Mod de Español)
```

---

## 4. Transición `LauncherActivity` → `Dod3Activity`

Al iniciar el juego desde `launchGame()`:

1. Verifica el permiso de almacenamiento y confirma que la `.iso` y el parche `1.01` estén presentes.
2. Pausa `MenuBgmPlayer` y marca el inicio de sesión en `CrashReporter`.
3. Envía a `Dod3Activity` un `Intent` con la configuración actual de interfaz y runtime:
   * Plantilla táctil (`pad_template`), visibilidad (`pad_visible`) y opacidad (`pad_opacity`).
   * Configuración del monitor de rendimiento (`fps_hud`, `perf_style`, `perf_pos`, `perf_size`, `perf_bg_opacity` y métricas activas).
   * Driver Vulkan seleccionado (`custom_driver_id`, `custom_driver_dir`, `custom_driver_lib`, `custom_driver_label`) más flags de Adreno/Turnip.
4. `Dod3Activity` inyecta las variables necesarias al entorno nativo antes de cargar `libSDL2.so` y `libdod3.so`, monta las superposiciones táctiles y el Menú Rápido (accesible con botón Back o combinación de mando), y escucha eventos desde el núcleo nativo para notificaciones de trofeos o cierre seguro tras autoguardado.

---

## 5. Gestión de drivers Vulkan personalizados

El soporte de drivers externos funciona coordinando la capa Java con el cargador nativo (`src/kernel/android_vk_driver.cpp` + `libadrenotools`):

1. `DriverManager` extrae el `.so` del driver en un directorio privado ejecutable de la aplicación (`noBackupFilesDir`), evitando restricciones de ejecución en `/sdcard/`.
2. `Dod3Activity` pasa la ruta del directorio y nombre del `.so` al entorno nativo antes de inicializar Vulkan.
3. En C++, `android_vk_driver.cpp` carga mediante `adrenotools_open_libvulkan` las bibliotecas auxiliares `libhook_impl.so`, `libmain_hook.so`, `libfile_redirect_hook.so` y `libgsl_alloc_hook.so` (ubicadas en `jniLibs/arm64-v8a/`) para redirigir `dlopen` hacia el driver seleccionado sin permisos root.
4. Si `:game` aborta antes de completar el arranque gráfico, el guardia de `LauncherActivity` detecta el marcador de sesión incompleta y restablece el driver a `System` para evitar bucles de cierre.
