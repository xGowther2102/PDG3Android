<p align="right">
  <b>Español</b> | <a href="README.en.md">English</a>
</p>

# PDG3Android — Proyect Drakengard 3 Android (PS3 → Android ARM64)

<p align="center">
  <img src="assets/pdg3android_logo_white_rounded.png" alt="PDG3Android Logo" width="520" />
</p>

> **Versión actual:** `v0.6.6` · **Creador del port Android:** `xGowther2102`  
> Basado en el trabajo original de recompilación [dod3-recomp](https://github.com/soyjxck/dod3-recomp) y [ps3recomp](https://github.com/soyjxck/ps3recomp).

**PDG3Android** es un port nativo de **Drakengard 3 (BLUS31197)** para Android mediante **recompilación estática PPU/SPU a ARM64** en lugar de emulación tradicional. Las funciones originales del ejecutable de PlayStation 3 se traducen a C++ nativo de 64 bits sobre una implementación propia HLE, **Vulkan nativo**, **SPIR-V**, audio MP3/PCM y sistema de archivos virtual con lectura directa de ISO, `.pkg` y mods sin descomprimir.

---

## Aviso Legal

**PDG3Android** es un proyecto independiente y sin fines de lucro desarrollado con fines técnicos y de preservación. No tiene afiliación, respaldo ni relación alguna con **Square Enix**, **Access Games** ni **Sony Interactive Entertainment**. Todas las marcas registradas, nombres y derechos de autor pertenecen a sus respectivos propietarios.

* Este repositorio y los APK publicados **no contienen material protegido por derechos de autor**: no incluyen imágenes `.iso`, ejecutables originales de consola (`EBOOT`), archivos `.pkg`, claves, texturas, audio ni cinemáticas del juego.
* Para usar el port necesitas aportar tu propia **copia de respaldo legítima** de *Drakengard 3* (región USA `BLUS31197`) y su actualización oficial `1.01`.
* No se ofrece soporte ni enlaces para descargar archivos con derechos de autor o copias no autorizadas.

---

## Estado del proyecto

**Versión actual:** `v0.6.6` — **En desarrollo activo (Jugable)**

| Área | Estado | Notas |
| :--- | :--- | :--- |
| Núcleo nativo ARM64 y motor Vulkan (Stock) | Funcional | Jugable en **Adreno**, **Mali** y **PowerVR**; optimización paralela de shaders y caché persistente. |
| Audio, VFS, DLCs, Mods y Traducción ES | Funcional | Lectura directa sin descomprimir y gestión individual desde el launcher. |
| Controles táctiles, mandos, Menú Rápido, Trofeos y Respaldos `.zip` | Funcional | Plantilla `Zero`, editor de layout, ajustes en vivo y respaldo portátil. |
| `Drivers GPU (Exp.)` (Adreno Turnip / Mali PanVK) | Experimental | Depende de SoC, versión de Android y driver; incluye reversión automática a Stock. |
| `Trucos Experimentales` | Experimental | Separados de los trucos base estables dentro de la pestaña *Trucos*. |
| Relación de aspecto panorámica (`20:9` / `21:9`) | Parcial | Desplazamiento leve en algunos elementos del HUD (`16:9` conserva alineación exacta). |

---

## Componentes generales y repositorios base

### Arquitectura y herramientas generales
* **Recompilación estática PPU / SPU a ARM64:** traducción de ejecutables PS3 a C++ nativo ejecutado directamente sobre la CPU sin interpretación JIT.
* **Renderizado Vulkan Nativo + SPIR-V + PSO Cache:** compilación en caché persistente, descriptor sets optimizados y shaders de post-procesado.
* **Sistema de archivos virtual directo (VFS):** lectura al vuelo desde ISO desencriptada, Update `1.01`, DLCs `.pkg` y mods `.pkg` / `.zip` en `/sdcard/Drakengard3/`.
* **Entrada híbrida SDL2 + plantillas táctiles:** compatibilidad con mandos Bluetooth/USB mediante `gamecontrollerdb.txt` y controles táctiles adaptativos.
* **Cadena de compilación Android (`arm64-v8a`):** Android NDK (Clang/LLVM), CMake, Ninja y Gradle con aislamiento de proceso `:game` y sistema de diagnóstico.

### Repositorios utilizados y créditos técnicos
* **★ [dod3-recomp](https://github.com/soyjxck/dod3-recomp) *(Repositorio principal)*:** lifting estático de Drakengard 3, parches del motor Unreal Engine 3 y launcher base.
* **[ps3recomp (Fork principal)](https://github.com/soyjxck/ps3recomp):** implementación HLE de syscalls LV2, VFS virtual, audio y backend Vulkan / SPIR-V.
* **[ps3recomp (Proyecto original — `sp00nznet`)](https://github.com/sp00nznet/ps3recomp):** arquitectura base del recompilador estático de PlayStation 3.
* **[SDL2](https://github.com/libsdl-org/SDL):** capa multimedia Android para ventana, audio e integración táctil/mandos.
* **[SDL_GameControllerDB](https://github.com/mdqinc/SDL_GameControllerDB):** definiciones comunitarias de mapeo para controles Xbox, PlayStation, Switch y genéricos en Android.
* **[glslang · SPIRV-Tools · SPIRV-Cross](https://github.com/KhronosGroup/glslang):** traducción y optimización de shaders RSX/HLSL a bytecode SPIR-V para Vulkan.
* **[ps3libraries](https://github.com/ps3dev/ps3libraries):** referencia de librerías y utilidades del ecosistema homebrew PS3.
* **[minimp3](https://github.com/lieff/minimp3) & zlib:** decodificación de pistas de audio MP3 y descompresión nativa EdgeZlib.
* **[libadrenotools](https://github.com/bylaws/libadrenotools):** carga dinámica de drivers Vulkan personalizados en Android (Adreno Turnip / Qualcomm y Mali PanVK en modo experimental).

### Mención honorífica
* **[TraduSquare](https://tradusquare.es/proyectos/drakengard-3/) y el equipo de Traducciones Vacuno:** reconocimiento especial por el proyecto de traducción al español de *Drakengard 3* (historia principal, menús, capítulos DLC y cinemáticas subtituladas), compatible como complemento opcional en `/sdcard/Drakengard3/mods/`.

---

## Capturas de muestra

| Launcher (`v0.6.4`) | En juego (HUD y controles táctiles) |
| :---: | :---: |
| ![Launcher PDG3Android](docs/screenshots/launcher.png) | ![En juego Drakengard 3](docs/screenshots/in_game.jpg) |

| Guía paso a paso | Información y Protagonista |
| :---: | :---: |
| ![Guía de instalación](docs/screenshots/setup_wizard.png) | ![Información del proyecto](docs/screenshots/info.png) |

<p align="center">
  <b>Menú Salir al Launcher al pulsar Atrás</b><br />
  <img src="docs/screenshots/exit_overlay.png" alt="Menú Salir al Launcher" width="540" />
</p>

---

## Características principales

### Motor nativo y renderizado Vulkan
* **Perfiles gráficos rápidos:** *Recomendado*, *Baja* (`480p`, alcance y vegetación reducidos + modo UE3 bajo), *Media* (`540p · 30 FPS`), *Alta*, *Muy Alta* y *Personalizado* accesibles desde *Inicio* y *Gráficos*.
* **Escalado, distancia y sincronización:** resolución configurable (`0.5x`, `0.67x` 480p hasta `2.0x`), alcance de dibujado (`0.5x`–`10x`), LOD de vegetación (`0.4x`–`10x`), **Geometría y texturas UE3 bajas** (mantiene nítido el HUD), límite de FPS (`30`, `60`, *Adaptativo*, *Sin límite*), V-Sync, FXAA, AF (`1x`–`16x`), sombras (*Off*–*Ultra*), Post-FX, DoF, Motion Blur y distorsión de combate.
* **Optimizaciones Vulkan y SPU:** agrupado por pase para GPUs móviles, barreras de imagen y actualización de descriptores aceleradas, descarte de profundidad en pases 2D/Post-FX, menor consumo de RAM y CPU, caché de pipelines Vulkan y SPIR-V en `/sdcard/Drakengard3/cache/` (conservada entre actualizaciones del APK y guardada automáticamente al pasar a segundo plano), optimización SPIR-V en paralelo, opción **`Sync Shader Compile`** en *Sistema*, **Modo Baja Latencia (`OneFrameThreadLag=0`)**, expansión `R8_UNORM → RGBA8`, dependencias de *render pass* y barreras reforzadas para Turnip, corrección de `preTransform`, arreglo del parpadeo de la barra de vida del HUD sobre 35 FPS, fallback automático de formato de profundidad y compatibilidad de samplers para GPUs **Mali / PowerVR**, priorización QoS de audio y arreglos de timing/cámara en dragón a 60+ FPS.
* **Medidor de rendimiento en juego:** barra HUD configurable con FPS, frametime (`ms`), carga/frecuencia de CPU, reloj/carga de GPU, RAM y temperatura.

### Gestor de archivos, DLCs y Mods
* **Lectura directa sin descomprimir:** lee la imagen `.iso` desencriptada (USA), actualización oficial `1.01` `.pkg`, los 20 paquetes DLC oficiales (`NPUB31251`, sin requerir `.rap`/`.edat`) y mods `.pkg` / `.zip`.
* **Asistente de instalación en 4 pasos:** verificación guiada al primer inicio (permisos, archivos obligatorios, DLCs opcionales y mods con alertas ante rutas incorrectas).
* **Separación estricta de carpetas y soporte Español:** activación o desactivación individual de paquetes opcionales en `/sdcard/Drakengard3/mods/` (incluidos parches de Traducción al Español y `MOVIES.ZIP`).
* **Respaldo portátil de partidas (`.zip` Android ↔ PC):** desde *Archivos*, exporta e importa `savedata/` y `trophies/` en archivos `.zip` portátiles con copia de seguridad automática previa en `backups/` y verificación para evitar sobrescrituras mientras `:game` está en ejecución.

### Menú rápido, Trofeos, Trucos y Drivers GPU
* **Menú Rápido en partida:** al pulsar **Atrás** durante el juego se despliega un panel Material Dark con ajustes en tiempo real (FPS, FOV, AF, sangre, Post-FX/DoF/Motion Blur, **Modo Baja Latencia**, trucos base, HUD de rendimiento y controles táctiles) junto con **protección de guardado al salir** que espera a que finalice el autoguardado antes de cerrar `:game`.
* **[NUEVO - EXPERIMENTAL] Herramientas EBOOT 1.01 en Menú Rápido:** consola de comandos UE3 integrada con botones directos para activar/salir de **FreeCam**, ocultar **HUD** (modo foto), **Pause**, **FreezeAll**, **Slomo 0.5x**, **Wireframe**, **Stat Unit / Stat FPS**, catálogo de **Comandos**, entrada manual y **Restaurar todo**.
* **Trofeos PS3 (`NPWR04682`):** visor integrado en el launcher (con desplazamiento corregido en la lista de trofeos desbloqueados) y notificaciones *toast* en pantalla con el ícono PNG del trofeo al desbloquearse en partida.
* **[NUEVO - EXPERIMENTAL] Drivers GPU Vulkan (`Drivers GPU (Exp.)`):** nueva pestaña lateral destacada como zona experimental e impulsada por `libadrenotools`, con soporte para importar drivers locales `.zip` o usar el **instalador automático online** conectado a repositorios comunitarios de **Adreno (Turnip / Gen8 / Qualcomm)** y **Mali / Immortalis (PanVK)**; incluye validación ELF64/API, caché de shaders separada por driver, **Modo Turbo Adreno (Exp.)**, **Modo Turnip Sysmem (`TU_DEBUG=sysmem`)** para evitar parpadeos negros en Turnip GMEM y **reversión automática al driver Stock** si el juego falla al arrancar.
* **[NUEVO - EXPERIMENTAL] Trucos Experimentales:** la pestaña *Trucos* ahora separa los trucos base estables de la nueva sección dedicada a **Trucos Experimentales**.

> [!WARNING]
> **Zona Experimental (`Drivers GPU (Exp.)` y `Trucos Experimentales`):** estas funciones son experimentales y su estabilidad varía según tu SoC, versión de Android y driver elegido. Si usas Mesa Turnip y notas parpadeos negros, activa **`Modo Turnip Sysmem`**; si un driver falla al arrancar, el launcher revierte automáticamente al driver **Stock**.

### Controles, diagnóstico y estabilidad
* **Controles táctiles `Zero` y mandos:** plantilla **`Zero` (por defecto)** con íconos personalizados según la acción en pantalla y cambio automático entre combate a pie y modo Dragón + glifos nativos, además de *Auto*, *Xbox*, *PS3*, *PS4*, *PS5* y *Switch*; layout rediseñado para no tapar el HUD, **editor visual para mover/redimensionar cada control** desde el launcher o en vivo en juego (`✎`), soporte Bluetooth/USB (`SDL2` + `gamecontrollerdb.txt`) y mapeo *View* → `SELECT`.
* **Launcher bilingüe:** selector completo en **Inglés / Español** con tipografía Serif unificada.
* **Regreso limpio al launcher:** al pulsar el botón o gesto **Atrás** durante la partida se abre la confirmación *Salir al Launcher* (`Seguir jugando` / `Salir al launcher`), liberando completamente el proceso `:game`.
* **Captura de errores y exportación `.txt`:** detección automática de excepciones Java y cierres nativos (`ApplicationExitInfo`) al reabrir el launcher, con diálogo para **copiar el informe al portapapeles** o **guardarlo en `.txt`** dentro de `/sdcard/Drakengard3/logs/`.

---

## Requisitos
* Android **8.0** o superior (`API 26+`, arquitectura **`arm64-v8a`**) con GPU **Vulkan 1.1+** y **6 GB de RAM** (8 GB recomendados).
* **Procesador mínimo (preset `Baja` · 480p):** **Snapdragon 865 / 870** o **MediaTek Dimensity 8100** (o equivalente).
* **Procesador recomendado (540p–720p estables):** **Snapdragon 8+ Gen 1 / 8 Gen 2** o **MediaTek Dimensity 9200** o superior.
* ~17 GB de espacio libre para ISO base + Update 1.01 (hasta ~35 GB si se agregan los 20 DLCs y mods de traducción/cinemáticas).

### Dispositivos probados
* **POCO F3** — Probado y verificado.
* **POCO F8 Pro** — Probado y verificado.

---

## Instalación

1. Descarga e instala el APK más reciente desde **[Releases](../../releases/latest)** (las actualizaciones pueden instalarse encima sin desinstalar ni perder tus partidas).
2. Abre **PDG3Android** y sigue el **asistente inicial integrado** para conceder permisos de almacenamiento y vincular tu copia de respaldo legítima del juego (USA `BLUS31197`) junto con su actualización `1.01` en `/sdcard/Drakengard3/`.
3. Si deseas añadir tus DLCs o mods opcionales (incluida la traducción al español de **[TraduSquare](https://tradusquare.es/proyectos/drakengard-3/)**), impórtalos directamente desde el asistente o las pestañas del launcher.
4. Selecciona el perfil gráfico adecuado para tu equipo y pulsa **Jugar**.

---

## Errores conocidos

* En relaciones de aspecto panorámicas (`20:9` / `21:9`), algunos elementos de la interfaz pueden verse ligeramente desplazados respecto al original; si prefieres el HUD exacto, selecciona `16:9` en el launcher.
* **Drivers GPU (Exp.)** y **Trucos Experimentales** son funciones experimentales cuya estabilidad depende del SoC, la versión de Android y el driver Vulkan elegido: si un driver Turnip presenta parpadeos visuales en GMEM, activa **`Modo Turnip Sysmem`**; si provoca un cierre al iniciar, el launcher revierte automáticamente al driver Stock.

---

## Historial de versiones

* **`v0.6.6` (Actual):**
  * **Menos tirones de shaders y caché persistente:** optimización SPIR-V en paralelo sin cuellos de botella, reducción de variantes duplicadas de pipelines y conservación de la caché de shaders al actualizar el APK, además de guardado automático de pipelines Vulkan al pasar a segundo plano.
  * **Mayor fluidez de CPU, audio y SPU:** mejoras en el despacho rápido SPU ARM64, ajuste de hilos en limpieza de memoria para Android y priorización de audio para evitar cortes en combates exigentes.
  * **Respuesta más rápida en controles y cámara:** nueva opción **Modo Baja Latencia** (`OneFrameThreadLag=0`), menor intervalo de lectura de mandos en Android, eliminación de zona muerta forzada en los sticks táctiles, redibujo ligero del pad en pantalla y arreglo de la velocidad de cámara en dragón a 60+ FPS.
  * **[NUEVO - EXPERIMENTAL] Herramientas EBOOT 1.01 en Menú Rápido:** consola de comandos UE3 integrada con accesos directos para **FreeCam** (activar y salir), ocultar **HUD**, **Pause**, **FreezeAll**, **Slomo 0.5x**, **Wireframe**, **Stat FPS / Stat Unit**, listado de **Comandos** y **Restaurar todo**.
  * **Mejoras de diseño, Trofeos y estabilidad Vulkan:** acabado visual Material Dark en botones, deslizadores y diálogos, corrección de desplazamiento en trofeos desbloqueados y correcciones de memoria, fugas de render targets y compatibilidad de samplers/formatos en Vulkan (Adreno, Mali y PowerVR).
* **`v0.6.5.1`:**
  * **Correcciones gráficas Vulkan (Stock y Turnip):** arreglo del parpadeo de la barra de vida del HUD por encima de 35 FPS, expansión `R8_UNORM → RGBA8` para fuentes/textos y sombras nítidas en Qualcomm Adreno Stock, corrección de `preTransform`, dependencias estrictas de *render pass* y barreras de subida para Mesa Turnip, y opción `Sync Shader Compile` en *Sistema*.
  * **[NUEVO - EXPERIMENTAL] Pestaña `Drivers GPU (Exp.)` e instalador automático:** soporte experimental de drivers Vulkan personalizados mediante `libadrenotools` (`.zip` local + catálogo online para **Adreno 6xx/7xx/8xx** y **Mali/Immortalis PanVK**), **Modo Turbo Adreno**, **Modo Turnip Sysmem (`TU_DEBUG=sysmem`)**, caché de shaders independiente por driver y protección de arranque con reversión automática a Stock.
  * **Menú Rápido en vivo y salida segura:** controles en tiempo real desde el menú **Atrás** (FPS, FOV, AF, sangre, Post-FX/DoF/Motion Blur, trucos, HUD y pad táctil) con espera automática si el juego está guardando partida.
  * **Trofeos PS3 (`NPWR04682`) y respaldo `.zip` de partidas:** visor `TROPHY.TRP` en el launcher, notificaciones *toast* con ícono PNG en partida y exportación/importación portátil `.zip` (Android ↔ PC) desde *Archivos* con respaldo automático previo en `backups/`.
  * **[NUEVO - EXPERIMENTAL] Trucos reorganizados (Base + Experimentales):** separación clara entre trucos base estables y la nueva sección **Trucos Experimentales**.
* **`v0.6.5`:**
  * **Gran mejora de rendimiento y estabilidad en GPUs móviles (Adreno y Mali):** optimización del motor Vulkan para reducir cortes de renderizado, barreras innecesarias, recargas de memoria y sobrecarga de CPU por cuadro.
  * **Menor consumo de RAM y menor calentamiento:** eliminación de esperas activas innecesarias en CPU y ajuste de los buffers de memoria en Android.
  * **Más nitidez en `Alta` y `Muy Alta`:** corrección del post-procesado por defecto en Android y calibración de los perfiles gráficos para evitar texturas pixeladas o texto borroso al subir la resolución.
  * **Ajustes extra en perfiles bajos y medios:** recorte de efectos secundarios costosos del motor (iluminación secundaria, sombras complejas y blur en personajes) manteniendo la legibilidad del juego.
* **`v0.6.4`:**
  * **Plantilla táctil `Zero` y editor de controles:** íconos personalizados por acción con cambio automático entre combate a pie y modo Dragón, glifos nativos integrados en pantalla, distribución limpia que no tapa el HUD y editor para mover/redimensionar cada botón desde el launcher o en vivo dentro de la partida (`✎`).
  * **Perfiles gráficos `Baja` / `Media` y modo UE3 bajo:** nuevo perfil *Baja* a `480p` (`0.67x`) con menor alcance de dibujado (`0.7x`), menor LOD de vegetación (`0.6x`) y calidad de mallas/texturas UE3 reducida manteniendo nítido el HUD (`DOD3_LOW_QUALITY`); perfil *Media* recalibrado (`540p · 30 FPS`) para gama media/alta.
  * **Optimizaciones portadas de `dod3-recomp v0.6.1` y `ps3recomp`:** copias Vulkan *scene-feedback* optimizadas (`RSX_SNAPSHOT_*`), función de contacto PhysX `0xDF90` (`spu_0020`) recompilada nativamente para ahorrar CPU en combate y correcciones de timing a 60+ FPS (`camera_push` y `text_reveal`).
  * **Compatibilidad Mali y Launcher bilingüe:** fallback automático de formato de profundidad (`D24S8` / `D32FS8`) para GPUs **Mali**, launcher traducido al Español e Inglés y tipografía Serif unificada.
* **`v0.6.3`:**
  * Botones táctiles dedicados para clic de joysticks (`L3` / `R3` o `LS` / `RS`) junto al botón combinado en el pad en pantalla.
  * Compatibilidad nativa con Android Game Mode (`isGame`, `GameManager` y señalización ADPF en el hilo principal del juego) para solicitar prioridad de rendimiento al sistema.
* **`v0.6.2`:**
  * Compatibilidad y estabilidad en Android 17 y Adreno 830 (`POCO F8 Pro`), junto con diálogos de fallo legibles.
  * Actualizador integrado vía GitHub Releases con aviso automático, notas de versión (**Qué hay de nuevo**) e instalador directo en la app.
  * Filtrado de mandos virtuales fantasma (`uinput-xiaomi` y similares), glifos de mando nativos y prevención de saltos accidentales de cinemáticas al tocar pantalla.
  * Mejoras de rendimiento en combates: compilación asíncrona de shaders, guardado asíncrono de caché Vulkan, `MAILBOX`, ADPF y ajuste dedicado de partículas/explosiones.
* **`v0.6.1`:**
  * Asistente de instalación renovado paso a paso en 4 etapas (*Permisos*, *Base obligatoria*, *DLCs* y *Mods/Resumen*).
  * Captura automática de fallos Java y cierres nativos con opciones para **copiar al portapapeles** o **guardar en `.txt`** dentro de `logs/` + exportación manual de diagnóstico desde *Archivos*.
  * Botón/gesto **Atrás** en juego con menú superpuesto para regresar limpiamente al launcher sin reiniciar el sistema.
  * Firma Release configurada (`keystore.properties` / variables `PDG3_*`) y organización del repositorio.
* **`v0.6.0`:**
  * Identidad completa **PDG3Android** (ícono adaptativo sin bordes blancos, banner del proyecto, pestaña *Información* con ficha de **Zero** y créditos de repositorios).
  * Medidor de rendimiento en tiempo real ampliado (FPS, ms, CPU, GPU, RAM, temperatura) y optimizaciones Vulkan/UE3 para combates exigentes.
  * Aislamiento de proceso del juego (`:game`) respecto al launcher y corrección de foco táctil tras bajar la barra de notificaciones.

---

## Compilación y estructura técnica

Las instrucciones detalladas para compilar el motor nativo (`libdod3.so`) y las variantes **Debug** / **Release** se encuentran en **[DEVELOPMENT.md](DEVELOPMENT.md)**.
