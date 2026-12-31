<p align="right">
  <b>Español</b> | <a href="CHANGELOG.en.md">English</a>
</p>

# Historial de versiones — PDG3Android

Registro de versiones anteriores del port Android de *Drakengard 3* (para la versión actual y detalles del proyecto, consulta **[README.md](README.md)**).

---

* **`v0.7.9`:**
  * **Modo Foto con Poses de Zero y Guía de Rama D:** selector nativo de poses desde la barra `CAM` con categorías (*Combate / Movimiento / Esquive / Daño / Evento / Otros*), buscador, línea de tiempo, bucle y velocidad (`0.25x/0.5x/1.0x`), funcional incluso con el mundo congelado; además de **guía visual de ritmo** opcional para la Canción Final (Rama D).
  * **Motor Vulkan, Frame Gen y correcciones gráficas:** corregidos los **cuadros oscuros/opacos en la sangre**, fusión directa de **SGSR2** al *swapchain*, ahorro de ancho de banda TBDR, pausa automática de **Generación de Fotogramas** en menús 2D, pausa y Modo Foto (sin *ghosting*), soporte **Frame Gen en 45 FPS**, mejoras de precisión en shaders/stencil y **10 repositorios adicionales para Mali**.
  * **Memoria, CPU, Mandos y Base de SoCs:** liberación proactiva de memoria al cambiar de app (reduce cierres LMK en equipos de **6 GB RAM**), mejoras de CPU/descompresión y **ADPF**, **remapeo nativo de mandos físicos** conservando `L2`/`R2` analógicos, menos ruido en logs y base ampliada a **29 perfiles / 85 SoCs** (incluyendo Snapdragon G2/G3, XRING O1, Dimensity 9400+/9400e/8450/8350, Exynos 1680, Kirin 8020 y Unisoc T820/T760).

* **`v0.7.8`:**
  * **Rendimiento en zonas densas y combates:** reducción drástica de llamadas de dibujo innecesarias y recorte de carga en sombras, vegetación y efectos pesados (gran mejora en puertas rojas y escenas densas).
  * **Generación de Fotogramas y Resolución Dinámica:** sincronización por hardware en pantallas **90/120 Hz** para una cadencia más suave, recuperación correcta de la resolución dinámica al estabilizarse el rendimiento y control de FPS en vivo.
  * **Estabilidad, RAM y compatibilidad de drivers:** caché de texturas comprimidas más holgada en dispositivos de **6 GB RAM**, mayor compatibilidad con **Turnip** en Adreno 6xx/8xx, menor uso de RAM en Vulkan, menos despertares de CPU con FPS fijos, arranque más rápido, **notificaciones de actualización en segundo plano** (fuera de la app) y perfiles recomendados recalibrados en el Launcher (con aviso inicial resaltado de 5 segundos y agradecimientos).

* **`v0.7.7`:**
  * **Compresión móvil de texturas (ETC2) y menor uso de RAM:** en GPUs sin soporte nativo de texturas BC (Mali/Immortalis y drivers Stock de Adreno), las texturas se convierten a formato comprimido móvil con caché local en lugar de quedar sin comprimir, bajando el consumo de RAM y el ancho de banda.
  * **Defensa activa contra OOM / cierres por memoria:** gestión dinámica de memoria en Vulkan y respuesta a presión de RAM en Android para liberar búferes y reducir cierres en equipos con poca memoria.
  * **Recuperación automática de driver y renderizador:** sistema en 2 etapas que revierte automáticamente al driver del sistema o arranca en modo seguro temporal (sin modificar `dod3.ini`) si un driver personalizado o configuración falla al iniciar.
  * **Correcciones gráficas y optimizaciones Vulkan móvil:** solucionado el cierre al arrancar en GPUs **Mali antiguos (`r32p1`)**, corregidos los **cuadros blancos en partículas**, mejoras específicas para GPUs móviles (TBDR) y compatibilidad ampliada con drivers **Turnip Vulkan 1.4**.
  * **Pacing, temperatura y audio:** mejor sincronización de fotogramas en paneles de **90/120 Hz**, **Thermal Guard escalonado** en RAM (sin sobreescribir `dod3.ini`), limpieza automática del audio al volver de segundo plano y eliminación de falsos reportes de bloqueo en pantallas de carga.
  * **Launcher y Menú Rápido:** corregido el cierre al seleccionar carpeta en tarjeta SD, aplicación fiable de ajustes en vivo desde el Menú Rápido (Hz, HDR, PostFX y avisos de reinicio), sincronización Launcher ↔ Juego y exportación `.zip` de diagnóstico unificada.

* **`v0.7.6`:**
  * **Generación de fotogramas, HDR10 y SMAA:** 3 modos seleccionables (*Rendimiento*, *Equilibrado* y *Calidad*) compatibles con drivers Stock y Turnip (pausa automática en cinemáticas y secuencias de ritmo), soporte **HDR10** en pantallas compatibles, nuevo suavizado **SMAA** y mejoras de encuadre panorámico en cinemáticas.
  * **Controles y experiencia móvil:** stick izquierdo flotante opcional, soporte de giroscopio, vibración háptica, control de frecuencia de pantalla (**Hz**) y gestión automática de **AudioFocus**.
  * **Carpeta personalizada y tarjeta SD externa:** selector de carpeta base del juego (incluida memoria SD externa) desde el asistente inicial o la pestaña *Archivos*.
  * **Exportar logs en `.zip`:** botón de 1 toque para guardar un paquete de diagnóstico limpio mediante el explorador de archivos del sistema.
  * **Catálogo de Drivers GPU mejorado:** detección automática de GPU para filtrar repositorios compatibles y soporte experimental añadido para GPUs **Samsung Xclipse** (junto a Adreno y Mali).
  * **Perfiles y Glosario actualizados:** más perfiles de dispositivos en *Auto-Checador de Gráficos* y Glosario ampliado a **50 fichas** (ES/EN).
  * **Rendimiento y estabilidad:** optimizaciones adicionales en CPU/GPU ARM64, arranque más rápido, APK más ligero, correcciones en vegetación (Cap. 3) / Resolución Dinámica, mejoras de compatibilidad en GPUs Mali y escritura más segura de partidas guardadas y trofeos.

* **`v0.7.5`:**
  * **Gráficos Vulkan y fluidez:** menor tiempo de espera y menos tirones al compilar shaders en Turnip, junto con mejoras de sombras, color y sincronización de cuadros.
  * **Cámara táctil, ahorro en segundo plano y Audio:** **Cámara táctil libre (`0.40×–2.50×`)** deslizando en el lado derecho de la pantalla, liberación automática de **Adreno Turbo** al salir a segundo plano y menor latencia de audio en **Modo Final D**.
  * **Rendimiento y diagnóstico:** optimizaciones generales en CPU/GPU ARM64, mejor detección y compatibilidad con drivers Turnip y registro automático ante bloqueos de GPU.

* **`v0.7.4` / `v0.7.4.1`:**
  * **Menú Rápido y compatibilidad Adreno 8xx:** pestaña **`GRÁFICOS`** en vivo + opacidad/lado + reinicio rápido (`↻`), recorte panorámico de cinemáticas (`>16:9`), filtro de sensores en mandos (`Razer`/`Xbox`/`PS`), OTA con **SHA-256**, **14 repositorios GPU**, mejoras de compatibilidad en Adreno 8xx y resumen de dispositivo en logs.

* **`v0.7.1`:**
  * **Corrección de físicas, cajas y botín:** restaurado el comportamiento correcto de gravedad, destrucción de cajas y suelta de ítems de enemigos y escenarios.
  * **Bloqueos en puertas rojas y estabilidad general:** corregido el bloqueo en lecturas interrumpidas (`EINTR`) del VFS, liberadas correctamente las páginas vigiladas al descargar texturas/memoria y eliminadas esperas bloqueantes en recuperación de superficie Vulkan y guardado del caché de pipelines.
  * **Controles táctiles (`L2` / `R2`) y mandos USB-C:** corregido el funcionamiento de `L2` y `R2` en todas las plantillas táctiles (cambio de arma) y desactivado HIDAPI en Android para que mandos USB-C como **Razer Kishi V2** funcionen dentro del juego igual que en el launcher.
  * **Visibilidad de escenarios en combate (p. ej. Cerbero):** corregido el conteo de consultas de oclusión en Vulkan móvil para evitar que el suelo o las paredes desaparezcan durante el combate.
  * **Traducción al español sin DLCs oficiales:** montaje en dos pasadas en el VFS para omitir carpetas de traducción de DLCs cuando no están instalados los DLCs oficiales correspondientes, evitando cierres al iniciar partida.
  * **Estabilidad en Vulkan (incluyendo Adreno 840):** sincronización segura del anillo de fences, manejo protegido ante errores de envío/presentación, preservación de precisión flotante (`SignedZeroInfNanPreserve`) en shaders y registro automático de diagnóstico ante congelamientos en `dod3.log`.

* **`v0.7.0`:**
  * **Estabilidad ARMv8.0-A y rendimiento nativo ARM64:**
    * Corrección de compatibilidad estricta con **ARMv8.0-A**, eliminando cierres `SIGILL` en dispositivos sin instrucciones LSE/ARMv8.1+.
    * Ampliación de la ejecución nativa ARM64 a **799 funciones recompiladas** (límite interno ampliado a `2048`) manteniendo optimizaciones de partículas y física para Android.
    * Compilación de **7 tareas SPU en regiones vectorizadas NEON** y activación de los **7 hooks DSP nativos de MultiStream** con modo de redondeo FPCR ARM64.
    * **Ruta rápida FIFO del RSX:** soporte de bloques incrementales de constantes (`0x1EFC`–`0x1F7C`), procesamiento rápido por página IO de `1 MiB` y salto optimizado de NOPs, reduciendo la carga de CPU en escenas densas; recorte del búfer de constantes VS en Vulkan.
    * Reducción de sobrecarga en CPU (`lwmutex` con futex nativo, *backoff* en `GETLLAR` SPU, sondeo de carga en reposo, *timer slack* optimizado y tablas MP3 transpuestas), además de cámara vertical más suave a **60 FPS**.
  * **Rediseño horizontal del launcher, audio y personalización:**
    * Nuevo launcher horizontal con navegación superior (*Jugar*, *Ajustes*, *Mando*, *Trofeos*, *Archivos*, *Info*), tarjetas con arte en alta definición y descripciones claras.
    * **3 paletas visuales** (*Carmesí Zero*, *Libro de Ramas*, *Monocromo*), selector de **tipografía del launcher** (para evitar sobreescrituras de fuentes del sistema) e **icono de app intercambiable** (*Logo PDG3Android* / *Zero y Mikhail*) con reinicio automático al cambiarlo.
    * **Música coral original de menú** (modos *Loop continuo*, *Fade in/out* y control de volumen) y **efectos de sonido de interfaz** (`SoundPool`), con reproducción continua al cambiar tema/fuente/idioma/icono y liberación limpia al entrar al juego.
    * Cuadro inicial de **Novedades y Ajustes Rápidos** + resumen interactivo de **Info** en la primera apertura de la versión, y sección **Info** renovada (arquitectura, créditos, aviso legal, plataformas *Recompa.app* / *Android Ports* y apoyo voluntario en *Ko-fi* y *PayPal*).
  * **Mandos, HUD y calidad de vida en partida:**
    * Remapeo personalizado de **botones del mando físico** y estilos de glifos en pantalla (*Xbox*, *PlayStation*, *Switch*, *Auto* y *Zero*), además de visualización de progreso por trofeo.
    * Reubicación inteligente de los botones superiores (**`PAD` / `✎` / `CAM`**) para no solaparse con el medidor de rendimiento en ninguna posición (izquierda, centro o derecha), y lectura de **frametime real (`ms`)** en el HUD.

* **`v0.6.9`:**
  * **Núcleo ARM64, TLS nativo y SPU/SIMD acelerado:** visibilidad oculta (`-fvisibility=hidden` / `-Wl,-Bsymbolic`) y TLS ELF nativo en Android 10+ (`API 29+`), optimización `-O3` con instrucciones LSE/CRC en runtime/SPU, rutas vectorizadas ARM64 NEON para `spu_fc*` / `spu_shufb` y bucles de matemáticas y partículas, hooks nativos `msdsp` para audio y mayor aceleración de rutinas nativas en ARM64.
  * **Motor Vulkan móvil y optimización de shaders:** compilación paralela sin bloqueo de PSO en 4 hilos con deduplicación *single-flight* de SPIR-V, optimización completa `RegisterPerformancePasses()` activa por defecto para evitar *spilling* en drivers Qualcomm Stock, caché persistente de *descriptor sets* por cuadro, copia directa de constantes VS a staging, estrechamiento de barreras TBDR + *hoisting* de subidas, `16 MiB` en buffers staging / `8,192` ranuras de descriptores y fusión FSR 1.0 `RCAS` + `preTransform` tanto en `16:9` como en pantallas panorámicas.
  * **Cargas más rápidas y combate/cinemáticas más estables:** consulta *virtual-first* y búfer ampliado en el VFS Android, contador O(1) `vm_watch_write_gen()` con omisión de planos de vídeo Bink para eliminar picos de fallos de página al iniciar cinemáticas, presupuesto suave de partículas en Android (`DOD3_PARTICLE_CAP`) para combos largos, escalado configurable de escombros en cajas fracturables manteniendo la limpieza de fragmentos, LOD dinámico de NPCs, búsqueda O(1) de Cámara Libre y filtrado de luces en vegetación SpeedTree.

* **`v0.6.8`:**
  * **Mayor rendimiento en ARM64 y estabilidad en combate:** optimización del código nativo y de la compilación para Android orientada a elevar los FPS y estabilizar el frametime en combate, junto con ajustes de precisión por encima de 30/60+ FPS (consumo de la barra Intoner y expiración de proyectiles del dragón).
  * **Escalado AMD FSR 1.0 y optimizaciones Vulkan móviles:** soporte de **AMD FSR 1.0 (`EASU + RCAS`)** y modo **Solo nitidez (`RCAS`)** con enfoque configurable (`0.3`–`0.9`), `VK_DYNAMIC_STATE_DEPTH_BOUNDS`, barreras acotadas de *snapshot* (`RSX_SNAPSHOT_SCOPED_BARRIERS`), compilación de shaders fuera del bloqueo de pipelines y guardado no bloqueante del caché PSO.
  * **Nuevo perfil `6 GB / Gama baja` y control de física/partículas:** perfil rápido dedicado (`0.5x · 30 FPS`, cachés GPU/RAM reducidas y sugerencia automática en equipos de 6 GB / Mali / gama baja), límite dinámico de `MaxPhysicsSubsteps`, ajuste de LOD de partículas y omisión de viento de follaje (`UpdateWind`) en perfiles bajos.
  * **Modo Foto (`CAM`) y Combos de mando:** botón táctil `CAM` con barra flotante plegable (*Congelar*, *HUD*, *Slomo*, *FOV*, *TP*, *Ocultar UI* y *Salir*), leyenda contextual, combos desde mando (`SELECT + R3/L3/Cruceta/Start`) y atajos directos dentro de Cámara Libre.
  * **Mods de scripts (`SQEX03GAME.XXX`), JP DLC Undub, HUD panorámico y estabilidad Android:** parcheo en memoria compatible con mods y traducciones que reemplazan `SQEX03GAME.XXX` conservando el menú de Ajustes, soporte y detección de **JP DLC Undub**, mejora de proyección de marcadores del HUD en pantallas panorámicas (`20:9` / `21:9`) y protección en `AndroidManifest` contra reinicios innecesarios ante cambios de configuración.

* **`v0.6.6`:**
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

---

*Para versiones anteriores (`v0.6.5` e inferiores), consulta el historial completo en **[Releases](../../releases)**.*
