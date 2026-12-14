package com.pdg3android.xgowther2102;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Complete technical Glossary explaining every Graphics, Scene/UE3, Driver/Shader,
 * Performance/Thermal, and Controls/Tools option in PDG3Android along with
 * real GPU/CPU/RAM/Battery impact and practical per-tier recommendations.
 */
public final class GraphicsGlossary {

    public static final int CAT_GRAPHICS    = 0;
    public static final int CAT_SCENE       = 1;
    public static final int CAT_PERFORMANCE = 2;
    public static final int CAT_CONTROLS    = 3;

    public static final class Entry {
        public final int category;
        public final String titleEs;
        public final String titleEn;
        public final String key;
        public final String descEs;
        public final String descEn;
        public final String impactEs;
        public final String impactEn;
        public final String recEs;
        public final String recEn;

        Entry(int category, String titleEs, String titleEn, String key,
              String descEs, String descEn, String impactEs, String impactEn,
              String recEs, String recEn) {
            this.category = category;
            this.titleEs = titleEs;
            this.titleEn = titleEn;
            this.key = key;
            this.descEs = descEs;
            this.descEn = descEn;
            this.impactEs = impactEs;
            this.impactEn = impactEn;
            this.recEs = recEs;
            this.recEn = recEn;
        }
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();
    static {
        // --- 0: GRÁFICOS Y PANTALLA (15) ---
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Resolución Interna", "Internal Resolution", "RSX_SCALE",
                "Escala base a la que se renderiza el juego antes de escalar a tu pantalla (0.5x=360p, 0.75x=540p, 1.0x=720p nativo PS3, 1.25x=900p, 1.5x=1080p).",
                "Base rendering resolution before scaling to display (0.5x=360p, 0.75x=540p, 1.0x=720p PS3 native, 1.25x=900p, 1.5x=1080p).",
                "GPU: Muy alto · VRAM/Calor: Alto",
                "GPU: Very high · VRAM/Heat: High",
                "6 GB/Gama media: 0.75x · Gama alta (8+ GB): 1.0x–1.25x.",
                "6 GB/Mid-range: 0.75x · Flagship (8+ GB): 1.0x–1.25x."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Resolución Dinámica", "Dynamic Resolution", "RSX_DYN_RES",
                "Ajusta la escala interna automáticamente usando una media móvil del frametime para evitar caídas bruscas cuando hay muchos enemigos o efectos.",
                "Automatically adapts internal resolution scale from live frametime EMA to prevent sudden frame drops in busy combat.",
                "Estabilidad FPS: Muy positiva · GPU: Adaptativo",
                "FPS stability: Very positive · GPU: Adaptive",
                "Activar casi siempre; desactivar solo en Modo Final D o si prefieres escala fija.",
                "Keep On for most runs; turn Off only for Final D Mode or fixed sharpness."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Piso Mínimo Dinámico", "Dynamic Resolution Floor", "RSX_DYN_RES_MIN",
                "Define hasta qué porcentaje mínimo (50%, 60% o 75%) puede bajar la resolución dinámica bajo carga extrema sin destruir el detalle.",
                "Sets the lowest internal resolution floor (50%, 60%, or 75%) that Dynamic Resolution can reach under heavy GPU load.",
                "Claridad mínima vs. Margen de FPS",
                "Minimum clarity vs. FPS headroom",
                "60% equilibrado · 50% para GPU modesta a 60 FPS · 75% en Snapdragon 8 Gen 2+.",
                "60% balanced · 50% for modest GPUs targeting 60 FPS · 75% on Snapdragon 8 Gen 2+."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "FSR 1.0 (EASU + RCAS)", "FSR 1.0 (EASU + RCAS)", "RSX_FSR=1",
                "Escalador espacial completo en 2 pasadas: EASU reconstruye bordes sin dientes de sierra y RCAS recupera nitidez sin halos excesivos.",
                "Full 2-pass spatial upscaler: EASU reconstructs clean edges and RCAS restores sharpness without heavy ringing.",
                "GPU: Medio (2 pases) · Nitidez: Alta",
                "GPU: Medium (2 passes) · Sharpness: High",
                "Ideal si juegas en 0.75x/1.0x en pantallas 1080p+ y sobra algo de GPU.",
                "Great if playing at 0.75x/1.0x on 1080p+ screens with GPU headroom."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "RCAS (Solo Nitidez)", "RCAS (Sharpen Only)", "RSX_FSR=2",
                "Aplica únicamente el pase de realce adaptativo de contraste (RCAS) tras el escalado lineal, consumiendo menos GPU que FSR 1.0 completo.",
                "Runs only the adaptive contrast sharpening pass (RCAS) over bilinear upscaling, lighter than full 2-pass FSR 1.0.",
                "GPU: Bajo (1 pase) · Nitidez: Media-Alta",
                "GPU: Low (1 pass) · Sharpness: Med-High",
                "Útil cuando ya renderizas a 1.0x–1.5x y solo quieres imagen más nítida.",
                "Useful when rendering at 1.0x–1.5x and you only want extra crispness."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "SGSR2 (Reescalado Móvil 1-Pass)", "SGSR2 (1-Pass Mobile Upscaler)", "RSX_FSR=3",
                "Snapdragon Game Super Resolution en 1 sola pasada optimizada para GPUs móviles Adreno y Mali: reconstruye bordes y micro-contraste a bajo costo.",
                "Mobile-optimized 1-pass spatial/edge reconstruction shader tailored for Adreno and Mali GPUs at minimal ALU cost.",
                "GPU: Muy bajo · Mejor relación FPS/Calidad en móvil",
                "GPU: Very low · Best mobile FPS-to-quality ratio",
                "Opción recomendada por defecto en Android junto con Resolución Dinámica.",
                "Default recommended mobile upscaler alongside Dynamic Resolution."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Nitidez de Reescalado", "Upscaler Sharpness", "RSX_FSR_SHARP",
                "Intensidad del realce para FSR 1.0, RCAS y SGSR2 (0.3 suave, 0.5 medio, 0.7 alto, 0.9 máximo).",
                "Sharpening strength applied by FSR 1.0, RCAS, and SGSR2 (0.3 soft, 0.5 medium, 0.7 high, 0.9 maximum).",
                "GPU: Casi nulo",
                "GPU: Negligible",
                "0.5–0.7 en pantallas OLED; 0.3 si notas brillo/ruido en cabello o cadenas.",
                "0.5–0.7 on OLED screens; drop to 0.3 if hair/chains show shimmer."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Límite de FPS y Adaptativo", "FPS Cap & Adaptive Rate", "DOD3_FPS",
                "Desbloquea el tope original de 30 FPS a 40/45/60/90/120, Modo Adaptativo (baja el tope automáticamente en escenas pesadas) o Sin límite.",
                "Unlocks the original 30 FPS limit to 40/45/60/90/120 FPS, Adaptive (steps cap cleanly when needed), or Uncapped.",
                "CPU/GPU/Batería/Calor: Muy alto a >=60 FPS",
                "CPU/GPU/Battery/Heat: Very high at >=60 FPS",
                "Batería: 30–40 FPS · Fluido sostenido: 45–60 FPS o Adaptativo.",
                "Battery: 30–40 FPS · Sustained smoothness: 45–60 FPS or Adaptive."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Present Pacing", "Present Pacing", "RSX_PRESENT_PACE",
                "Espacia el inicio y entrega de cada frame de forma uniforme en lugar de presentar a ráfagas, reduciendo el micro-stutter percibido.",
                "Spaces frame start/presentation timing evenly instead of bursting frames back-to-back, smoothing perceived motion.",
                "Fluidez visual: Alta · CPU: Nulo",
                "Visual smoothness: High · CPU: Negligible",
                "Activado en Modo Final D o bloqueos a 30/40/60 FPS.",
                "Enable for Final D Mode or locked 30/40/60 FPS caps."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "V-Sync (Sincronía Vertical)", "V-Sync (Vertical Sync)", "RSX_VSYNC",
                "Sincroniza el intercambio del swapchain con el refresco de pantalla para evitar cortes horizontales (tearing).",
                "Synchronizes swapchain presentation with display refresh to eliminate horizontal screen tearing.",
                "Latencia: +<=1 frame · GPU: Nulo",
                "Latency: +<=1 frame · GPU: None",
                "Mantener activado salvo en pruebas de FPS máximos sin límite.",
                "Keep On unless benchmarking uncapped peak FPS."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Antialiasing FXAA", "FXAA Anti-Aliasing", "RSX_AA=fxaa",
                "Suaviza dientes de sierra en toda la imagen tras el renderizado. Rápido, aunque suaviza ligeramente texto/texturas finas.",
                "Post-process edge smoothing across the full frame. Fast, though slightly softens thin text and textures.",
                "GPU: Bajo-Medio (~0.5–1.5 ms)",
                "GPU: Low-Med (~0.5–1.5 ms)",
                "Útil en 0.5x–0.75x sin SGSR2; opcional si ya usas >=1.0x + SGSR2.",
                "Helpful at 0.5x–0.75x without SGSR2; optional at >=1.0x + SGSR2."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Filtro Anisotrópico", "Anisotropic Filtering", "RSX_ANISO",
                "Mejora la nitidez de suelos, caminos y muros vistos en ángulo oblicuo (1x, 2x, 4x, 8x, 16x).",
                "Sharpens ground, stone, and architecture textures viewed at shallow angles (1x, 2x, 4x, 8x, 16x).",
                "GPU/Ancho de banda: Bajo en 4x, Medio en 16x",
                "GPU/Bandwidth: Low at 4x, Medium at 16x",
                "4x para gama baja/media · 8x–16x en gama alta.",
                "4x for budget/mid-range · 8x–16x on flagships."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Relación de Aspecto", "Aspect Ratio", "DOD3_ASPECT",
                "Adapta la proyección horizontal y GUI a pantallas 16:9, 16:10, 20:9, 21:9 o Auto (ajuste automático al dispositivo).",
                "Adapts horizontal camera projection and aspect correction to 16:9, 16:10, 20:9, 21:9, or Auto.",
                "Rendimiento: Nulo · Inmersión panorámica: Alta",
                "Performance: None · Ultrawide immersion: High",
                "Auto en teléfonos 20:9 / 21:9 para evitar franjas negras o imagen estirada.",
                "Use Auto on 20:9 / 21:9 phones to avoid stretching or letterboxing."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Calidad de Sombras", "Shadow Quality", "DOD3_SHADOWS",
                "Regula resolución de mapas de sombras dinámicas y cascadas de Unreal Engine 3 (Off, Bajo, Original, Alto, Ultra).",
                "Controls dynamic shadow map resolution and cascade filtering in UE3 (Off, Low, Original, High, Ultra).",
                "GPU + VRAM: Medio-Alto en Alto/Ultra",
                "GPU + VRAM: Med-High at High/Ultra",
                "Original o Bajo en gama media/6 GB · Alto en Snapdragon 8 Gen 2+.",
                "Original or Low on mid-range/6 GB · High on Snapdragon 8 Gen 2+."));
        ENTRIES.add(new Entry(CAT_GRAPHICS,
                "Calidad de Texturas", "Texture Quality", "DOD3_TEX_QUALITY",
                "Limita el detalle máximo de los mipmaps cargados en memoria por UE3 (Original, Media, Baja).",
                "Caps maximum mipmap resolution streamed by UE3 into texture memory (Original, Medium, Low).",
                "RAM/VRAM: Muy alto · GPU: Bajo",
                "RAM/VRAM: Very high · GPU: Low",
                "Baja o Media en equipos de 6 GB RAM; Original en 8+ GB.",
                "Low or Medium on 6 GB RAM phones; Original on 8+ GB."));

        // --- 1: ESCENA Y MOTOR UE3 (12) ---
        ENTRIES.add(new Entry(CAT_SCENE,
                "Campo de Visión (FOV)", "Field of View (FOV)", "DOD3_FOV",
                "Añade +5° a +30° sobre el ángulo de cámara estándar para ver más enemigos y entorno alrededor de Zero o Mikhail.",
                "Adds +5° to +30° wider camera FOV so you see more surrounding enemies and arena space.",
                "CPU/GPU: Bajo (+5°/+10°) a Medio (+30°)",
                "CPU/GPU: Low (+5°/+10°) to Medium (+30°)",
                "+5° o +10° recomendado para combate ágil sin deformar bordes.",
                "+5° or +10° works best for combat visibility without fisheye distortion."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Distancia de Dibujado", "Draw Distance", "DOD3_DRAW_DISTANCE",
                "Multiplica el radio hasta donde UE3 renderiza rocas, puentes y objetos estáticos (0.5x a 10x).",
                "Scales the culling distance for static meshes, rocks, and props in UE3 (0.5x to 10x).",
                "CPU (draw calls) + GPU: Muy alto >1.0x",
                "CPU (draw calls) + GPU: Very high >1.0x",
                "0.7x para ahorrar batería/CPU · Original (1.0x) o 2x máximo en móvil.",
                "0.7x to save CPU/battery · Original (1.0x) or up to 2x on strong chips."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "LOD de Árboles y Follaje", "Tree & Foliage LOD", "DOD3_TREE_LOD",
                "Controla la distancia a la que árboles y vegetación cambian de modelos detallados a versiones simplificadas (0.4x a 10x).",
                "Controls when foliage and trees swap between full detail and simplified LOD meshes (0.4x to 10x).",
                "GPU (overdraw/vértices): Medio-Alto en bosques",
                "GPU (overdraw/vertices): Med-High in forest stages",
                "0.6x en gama media; Original en gama alta.",
                "0.6x on mid-range; Original on flagships."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Post-Proceso (PostFX)", "Post-Processing (PostFX)", "DOD3_POSTFX",
                "Activa la cadena de post-procesado de Unreal Engine 3: bloom, corrección de color, viñeta y resplandor de ataques.",
                "Enables UE3 post-process pipeline: bloom, color grading, vignette, and magic/hit glow.",
                "GPU: Alto (varios render targets por frame)",
                "GPU: High (multiple render targets per frame)",
                "Activado para fidelidad visual; desactivar solo si necesitas +15–25% FPS urgentes.",
                "Keep On for original look; turn Off only for an emergency +15–25% FPS boost."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Calidad de Post-Proceso", "PostFX Quality", "DOD3_POSTFX_QUALITY",
                "Elige entre resolución estándar del pase de post-proceso o muestreo de alta precisión.",
                "Selects between standard post-process pass precision or high-quality sampling.",
                "GPU: Medio en High",
                "GPU: Medium on High",
                "Original en dispositivos gama baja/media · High en GPU Tier 2+.",
                "Original on budget/mid-range · High on Tier 2+ GPUs."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Profundidad de Campo (DoF)", "Depth of Field (DoF)", "DOD3_DOF",
                "Desenfoca planos lejanos o cercanos en cinemáticas y diálogos para simular lente cinematográfica.",
                "Blurs foreground/background planes in cutscenes and dialogues for cinematic focus.",
                "GPU (ancho de banda): Medio en escenas",
                "GPU (bandwidth): Medium during cutscenes",
                "Opcional; desactivar mejora la nitidez y ahorra GPU.",
                "Optional; disabling sharpens distant scenery and saves GPU."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Motion Blur (Desenfoque de Movimiento)", "Motion Blur", "DOD3_MOTION_BLUR",
                "Aplica estelas de desenfoque durante giros rápidos de cámara y golpes velozes.",
                "Adds directional blur streaks during fast camera pans and dashes.",
                "GPU: Bajo-Medio",
                "GPU: Low-Medium",
                "Muchos jugadores lo desactivan a 60 FPS para mayor claridad en esquivas.",
                "Many players turn it Off at 60 FPS for cleaner dodge readability."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Distorsión / Refracción", "Distortion / Refraction", "DOD3_DISTORTION",
                "Renderiza ondas de calor, fuego de Mikhail y ondas de choque mediante copia de framebuffer.",
                "Renders heat waves, Mikhail fire distortion, and shockwaves using a scene copy pass.",
                "GPU: Medio durante dragón y magias",
                "GPU: Medium during dragon breath & magic",
                "Activar en gama media/alta; desactivar en GPU justa si hay bajones con fuego.",
                "Keep On on mid/high-end; disable on weak GPUs if dragon fire dips FPS."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Densidad de Partículas", "Particle Density", "DOD3_PARTICLES",
                "Escala la cantidad de chispas, plumas, sangre y efectos mágicos simultáneos (Bajas, Medias, Original).",
                "Scales simultaneous sparks, feathers, blood, and magic emitters (Low, Medium, Original).",
                "CPU + GPU (fillrate): Alto en combos masivos",
                "CPU + GPU (fillrate): High in crowded combos",
                "Medias en gama media · Original en gama alta.",
                "Medium on mid-range · Original on flagship devices."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Sangre en Pantalla", "Screen Blood", "DOD3_SCREEN_BLOOD",
                "Controla el salpicado de sangre sobre la cámara en modo Intoner o golpes (Original, Solo bordes, Desactivado).",
                "Controls blood splatter overlay on camera during Intoner mode/hits (Original, Border-only, Off).",
                "Rendimiento: Casi nulo · Visibilidad: Alta en Bordes/Off",
                "Performance: Negligible · Visibility: Clearer on Border/Off",
                "Solo bordes mantiene el toque estético sin tapar enemigos.",
                "Border-only preserves atmosphere while keeping center visibility clear."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Baja Calidad UE3", "Low UE3 Quality", "DOD3_LOW_QUALITY",
                "Simplifica materiales, reflejos y luces secundarias dentro del motor del juego para maximizar rendimiento.",
                "Simplifies UE3 shaders, reflections, and secondary lighting passes for maximum speed.",
                "GPU: Muy positivo · Fidelidad visual: Menor",
                "GPU: Very positive · Visual fidelity: Reduced",
                "Desactivado normalmente; activar solo en GPUs de entrada.",
                "Leave Off normally; enable only on entry-level GPUs."));
        ENTRIES.add(new Entry(CAT_SCENE,
                "Modo Baja RAM", "Low RAM Mode", "DOD3_LOW_RAM",
                "Restringe cachés de texturas y streaming de Unreal Engine para evitar que Android cierre el proceso por LMK (Low Memory Killer).",
                "Tightens UE3 texture streaming and memory pools to avoid Android Low Memory Killer crashes.",
                "RAM: Ahorro crítico · Posible ligera recarga de texturas",
                "RAM: Critical savings · Slight texture streaming trade-off",
                "Obligatorio en equipos de <=6 GB RAM; opcional en 8–16 GB.",
                "Essential on <=6 GB RAM devices; optional on 8–16 GB."));

        // --- 2: DRIVERS, SHADERS Y TÉRMICA (9) ---
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Drivers GPU (Sistema vs. Turnip)", "GPU Drivers (System vs. Turnip)", "Drivers GPU / Adrenotools",
                "El driver de Sistema usa el Vulkan nativo del fabricante. En Snapdragon/Adreno puedes cargar drivers Mesa Turnip (.zip) vía Adrenotools para corregir bugs gráficos o mejorar Vulkan.",
                "System driver uses OEM Vulkan. On Snapdragon/Adreno you can load custom Mesa Turnip (.zip) drivers via Adrenotools to fix rendering issues.",
                "Compatibilidad y compilación SPIR-V variable según GPU",
                "Compatibility & SPIR-V compile speed depend on GPU",
                "En Adreno 650/7xx prueba Turnip si hay artefactos; en Mali/Xclipse usa Sistema.",
                "On Adreno 650/7xx try Turnip if artifacts appear; Mali/Xclipse must use System."));
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Turnip Sysmem (TU_DEBUG=sysmem)", "Turnip Sysmem (TU_DEBUG=sysmem)", "TU_DEBUG=sysmem",
                "Fuerza al driver Turnip a evitar GMEM tiled en ciertos pases que fallan en GPUs específicas (como bugs de sombra o pantalla negra en Adreno concreto).",
                "Forces Turnip to bypass GMEM tiled rendering when specific passes corrupt or go black on certain Adreno chips.",
                "GPU/Ancho de banda: Costo medio · Estabilidad: Fix puntual",
                "GPU/Bandwidth: Medium cost · Stability: Targeted fix",
                "Activar solo si usas driver Turnip y ves corrupción gráfica.",
                "Enable only when using a Turnip driver that shows tile corruption."));
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Espera de Shaders Vulkan", "Vulkan Shader Wait", "DOD3_SHADER_WAIT",
                "Async compila en hilos de fondo sin congelar el juego (salto breve de 1 ms); Esperar Opacos frena brevemente objetos sólidos nuevos; Sync espera todo.",
                "Async compiles pipelines on worker threads without freezing (1 ms wait); Wait Opaque stalls briefly for solid draws; Sync blocks on all draws.",
                "Stutter: Casi cero en Async",
                "Stutter: Near-zero on Async",
                "Async recomendado siempre; Opacos si prefieres evitar objetos invisibles 1–2 frames.",
                "Keep Async normally; use Wait Opaque if brief invisible meshes bother you."));
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Pre-calentamiento de Shaders", "Boot Shader Prewarm", "DOD3_SHADER_PREWARM",
                "Compila los programas guardados en cache/guest durante la carga inicial para entrar a jugar con el caché listo.",
                "Compiles saved guest shader programs during boot loading so pipelines are ready before gameplay starts.",
                "Tiempo de arranque: +segundos · Stutter en partida: Menor",
                "Boot time: +few secs · In-game stutter: Lower",
                "Activar especialmente tras importar un pack .zip o actualizar drivers.",
                "Enable after importing a shader .zip pack or switching GPU drivers."));
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Packs Portables de Shaders (.zip)", "Portable Shader Packs (.zip)", "cache/guest + spirv",
                "Exporta o importa tus carpetas guest/ y spirv/ (independientes del driver binario) para compartir compilaciones previas entre usuarios sin perder compatibilidad.",
                "Exports/imports device-agnostic guest/ and spirv/ shader caches so players can share pre-discovered shaders cleanly.",
                "Disco: ~1–20 MB · Evita descubrir shaders desde cero",
                "Storage: ~1–20 MB · Skips discovering shaders from scratch",
                "Exportar tras completar capítulos; importar en Drivers GPU.",
                "Export after finishing chapters; import from Settings → GPU Drivers."));
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Modo Final D (Baja Latencia A/V)", "Final D Mode (Low Latency A/V)", "DOD3_FINAL_D_MODE",
                "Optimiza el timing para secuencias rítmicas estrictas: cola cellAudio de 2 bloques (~10.6 ms), present pacing activo, OneFrameThreadLag=0 y pausa resolución dinámica.",
                "Precision timing profile for rhythm boss sequences: ~10.6 ms cellAudio queue, present pacing On, OneFrameThreadLag=0, and pauses dyn-res.",
                "Latencia A/V: Mínima · CPU: Ligera exigencia extra",
                "A/V latency: Minimal · CPU: Slightly stricter",
                "Activar para el jefe de la Rama D; puedes togglearlo en vivo en el Menú Rápido.",
                "Enable for Branch D's final boss; toggle live anytime from the Quick Menu."));
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Baja Latencia UE3", "UE3 Low Latency", "DOD3_LOW_LATENCY",
                "Desactiva la cola de 1 frame entre el hilo de simulación del juego y el renderizado (OneFrameThreadLag=0).",
                "Disables the 1-frame ahead buffer between the game thread and render thread (OneFrameThreadLag=0).",
                "Respuesta al mando: Más directa · Estabilidad: Más sensible a picos CPU",
                "Input lag: Lower · Pacing: More sensitive to CPU spikes",
                "Ideal en equipos potentes a 60 FPS o si buscas respuesta inmediata.",
                "Great on fast chips at 60 FPS for crisp parry/dodge timing."));
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Adreno Turbo KGSL + ADPF", "Adreno Turbo KGSL + ADPF", "ADPF / DOD3_ADRENO_TURBO",
                "Adreno Turbo solicita relojes máximos de GPU KGSL con keep-alive cada 2 s tras pausas/notificaciones; ADPF reporta tiempos de frame a Android (API 33+).",
                "Adreno Turbo pins KGSL GPU clocks with 2s keep-alive across shade/resume; ADPF reports frame budget hints to Android PowerHAL (API 33+).",
                "Estabilidad GPU/CPU: Alta · Consumo/Calor: Mayor",
                "GPU/CPU clocks: High · Battery/Heat: Higher",
                "Usar en sesiones de 60 FPS; desactivar Turbo si priorizas batería o temperatura.",
                "Use for 60 FPS sessions; disable Turbo if prioritizing battery or cool temps."));
        ENTRIES.add(new Entry(CAT_PERFORMANCE,
                "Thermal Guard Automático", "Auto Thermal Guard", "thermal_guard",
                "Vigila el estado térmico de Android y °C de batería cada 6 s: al alcanzar >=42°C (MODERATE) baja escala/activa DynRes, a >=45°C limita a 45 FPS, y restaura al enfriar (<39.5°C).",
                "Monitors Android ThermalStatus and battery °C every 6s: steps scale down/enables DynRes at >=42°C, caps to 45 FPS at >=45°C, and restores below 39.5°C.",
                "Estabilidad sostenida: Muy alta en partidas largas",
                "Sustained stability: Very high on long play sessions",
                "Dejar activado en Ajustes Rápidos para evitar thermal throttling brusco.",
                "Keep On in Quick Menu to prevent sudden OEM thermal throttling."));

        // --- 3: PERFILES, CONTROLES Y HERRAMIENTAS (6) ---
        ENTRIES.add(new Entry(CAT_CONTROLS,
                "Perfiles Rápidos y Auto-Checador", "Quick Presets & Auto-Checker", "Recomendado / Batería / Fluido 60",
                "Recomendado aplica el perfil detectado para tu SoC; Batería fija 0.75x/30 FPS; Fluido 60 activa 60 FPS + DynRes + SGSR2. El Auto-Checador (experimental) compara cada ajuste con tu objetivo.",
                "Recommended applies the detected SoC profile; Battery sets 0.75x/30 FPS; Smooth 60 sets 60 FPS+DynRes+SGSR2. The Auto-Checker (experimental) audits each diff.",
                "Configuración en 1 clic",
                "1-click tuning",
                "Usa Recomendado como base y afina en el Menú Rápido dentro del juego.",
                "Start with Recommended and fine-tune live in the in-game Quick Menu."));
        ENTRIES.add(new Entry(CAT_CONTROLS,
                "Auto-ocultar Pad con Mando", "Auto-hide Pad on Gamepad", "pad_auto_hide_gamepad",
                "Detecta mandos físicos reales USB-C o Bluetooth (filtrando sensores internos) y oculta los controles táctiles automáticamente, volviendo a mostrarlos si se desconecta.",
                "Detects real USB-C/Bluetooth controllers (ignoring internal OEM virtual sensors) to hide on-screen buttons automatically on connect.",
                "Rendimiento: Nulo · Pantalla limpia al instante",
                "Performance: None · Clean view automatically",
                "Dejar activado si alternas entre mando físico y táctil.",
                "Keep On if you switch between a physical controller and touch."));
        ENTRIES.add(new Entry(CAT_CONTROLS,
                "Sensibilidad de Cámara y Háptica Táctil", "Touch Cam Sensitivity & Haptics", "pad_cam_sens / pad_haptics",
                "Ajusta en vivo la velocidad del stick derecho táctil (0.6x a 1.6x) y la vibración corta al pulsar botones en pantalla.",
                "Live multiplier (0.6x to 1.6x) for the touch right stick and subtle tactile vibration on button press.",
                "Comodidad táctil: Muy alta · Batería háptica: Mínima",
                "Touch feel: Very high · Battery: Negligible",
                "1.3x–1.6x facilita girar la cámara rápido en combates aéreos o suelo.",
                "1.3x–1.6x makes fast camera turns much easier on touchscreens."));
        ENTRIES.add(new Entry(CAT_CONTROLS,
                "Iconos y Plantillas de Mando", "Button Prompt Templates", "DOD3_PROMPTS / pad_template",
                "Cambia los glifos dentro del juego y del pad táctil entre Zero, PlayStation (PS3/PS4/PS5), Xbox, Nintendo Switch o Detección automática.",
                "Switches in-game button icons and touch overlays between Zero, PlayStation (PS3/PS4/PS5), Xbox, Switch, or Auto-detect.",
                "Rendimiento: Nulo",
                "Performance: None",
                "Auto detecta tu mando conectado; Zero es ideal si juegas en pantalla táctil.",
                "Auto matches connected pads; Zero works great for pure touch play."));
        ENTRIES.add(new Entry(CAT_CONTROLS,
                "HUD de Rendimiento en Vivo", "Live Performance HUD", "fps_hud / perf_*",
                "Muestra FPS, frametime (ms), uso de CPU, driver/VRAM GPU, RAM y temperatura de batería en barra compacta o panel detallado.",
                "Displays live FPS, frametime (ms), CPU load, GPU/driver info, RAM, and battery temperature as a bar or detailed overlay.",
                "CPU: Casi nulo",
                "CPU: Negligible",
                "Activar al ajustar gráficos; ocultar después si prefieres pantalla despejada.",
                "Use while tuning settings; hide afterward for clean visuals."));
        ENTRIES.add(new Entry(CAT_CONTROLS,
                "Modo Foto y Captura PNG Limpia", "Photo Mode & Clean PNG Screenshot", "FreeCam / PixelCopy PNG",
                "Modo Foto permite congelar el tiempo, ocultar HUD y mover la cámara libremente (FOV y slow-mo). Captura PNG oculta botones/menú y guarda la imagen directo en Imágenes/PDG3Android.",
                "Photo Mode freezes action, hides game HUD, and unlocks free camera (FOV & slow-mo). Screenshot hides touch overlays and saves full-res PNG to Pictures/PDG3Android.",
                "Almacenamiento: ~2–5 MB por PNG",
                "Storage: ~2–5 MB per PNG",
                "Usa Captura PNG desde el Menú Rápido tras encuadrar en Modo Foto.",
                "Frame your shot in Photo Mode, then hit Screenshot in the Quick Menu."));
    }

    private GraphicsGlossary() {}

    public static View buildGlossaryContent(Context ctx, ConsoleTheme.Palette pal, boolean es, int categoryFilter) {
        final float d = ctx.getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);

        int lastCat = -1;
        for (Entry e : ENTRIES) {
            if (categoryFilter >= 0 && e.category != categoryFilter) continue;

            if (categoryFilter < 0 && e.category != lastCat) {
                lastCat = e.category;
                TextView catHdr = new TextView(ctx);
                catHdr.setText(categoryTitle(e.category, es));
                catHdr.setTextColor(pal.accentBright);
                catHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                catHdr.setTypeface(Typeface.SERIF, Typeface.BOLD);
                LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                chLp.topMargin = Math.round(6 * d);
                chLp.bottomMargin = Math.round(6 * d);
                root.addView(catHdr, chLp);
            }

            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(ConsoleTheme.sharpRect(pal.rowBg, pal.border, Math.round(1 * d), 0));
            card.setPadding(Math.round(12 * d), Math.round(9 * d), Math.round(12 * d), Math.round(9 * d));
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = Math.round(7 * d);

            LinearLayout topRow = new LinearLayout(ctx);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView titleTv = new TextView(ctx);
            titleTv.setText(es ? e.titleEs : e.titleEn);
            titleTv.setTextColor(pal.text);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            titleTv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            topRow.addView(titleTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView keyTv = new TextView(ctx);
            keyTv.setText(e.key);
            keyTv.setTextColor(pal.muted);
            keyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            keyTv.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
            keyTv.setPadding(Math.round(6 * d), 0, 0, 0);
            topRow.addView(keyTv);
            card.addView(topRow);

            TextView descTv = new TextView(ctx);
            descTv.setText(es ? e.descEs : e.descEn);
            descTv.setTextColor(pal.text);
            descTv.setAlpha(0.88f);
            descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            descTv.setLineSpacing(Math.round(1.5f * d), 1.12f);
            descTv.setPadding(0, Math.round(4 * d), 0, Math.round(4 * d));
            card.addView(descTv);

            TextView impTv = new TextView(ctx);
            impTv.setText((es ? "Impacto: " : "Impact: ") + (es ? e.impactEs : e.impactEn));
            impTv.setTextColor(0xFF93C5FD);
            impTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            impTv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            card.addView(impTv);

            TextView recTv = new TextView(ctx);
            recTv.setText((es ? "Recomendado: " : "Tip: ") + (es ? e.recEs : e.recEn));
            recTv.setTextColor(0xFF86EFAC);
            recTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            recTv.setPadding(0, Math.round(2 * d), 0, 0);
            card.addView(recTv);

            root.addView(card, cLp);
        }
        return root;
    }

    public static String categoryTitle(int cat, boolean es) {
        switch (cat) {
            case CAT_GRAPHICS:    return es ? "GR\u00C1FICOS Y PANTALLA" : "GRAPHICS & DISPLAY";
            case CAT_SCENE:       return es ? "ESCENA Y MOTOR UE3" : "SCENE & UE3 ENGINE";
            case CAT_PERFORMANCE: return es ? "DRIVERS, SHADERS Y T\u00C9RMICA" : "DRIVERS, SHADERS & THERMAL";
            case CAT_CONTROLS:    return es ? "PERFILES, CONTROLES Y HERRAMIENTAS" : "PROFILES, CONTROLS & TOOLS";
            default:              return es ? "GLOSARIO" : "GLOSSARY";
        }
    }
}
