# OPUS Vintage

## Bases verificadas

- PODIUM `2eb5018be32e83df75d5db88c1df145faeeb10c4`.
- OPUS main `8d8511467d73c8fd57a76b7c7a83b717a54f191f`.
- Rama de trabajo `feat/opus-vintage-integration`.

[PROCEDENCIA.tsv](PROCEDENCIA.tsv) lista cada archivo trasladado. El namespace Kotlin original permite rastrear las clases. Los recursos de Android se agrupan bajo nombres propios cuando se requiere evitar colisiones. Se conservaron las licencias existentes de OPUS, los grabados del dispositivo, sonidos, pegatinas y modelos del donante. Los avisos de tipografías OFL, el modelo MediaPipe MagicTouch y LiteRT Apache 2.0 están en [donor-notices](donor-notices).

## Propietarios de estado

| Área | Propietario |
|---|---|
| Sesión, pista, transporte, cola e historial | `PlayerConnection`, `MusicService` y Room de OPUS |
| Ecualizador, procesadores y transición | `AudioLabStore` y DataStore de OPUS |
| Preferencias del dispositivo Vintage | `opus_vintage_device`, almacenamiento local de apariencia, stickers y selección local de carpetas |
| Cuenta y catálogo | Integración existente de YouTube Music en OPUS |
| Entrada y salida | El perfil abre el host original de Vintage dentro de MainActivity. El botón de carcasa y Back desde la raíz vuelven al host de OPUS. |

El código copiado contiene las composiciones del Shell, su rueda, cursores, teclado, Spectrum, letras, navegación de papel, espacio de stickers y guías. Se sustituyó la parte del host que construía Modern y los propietarios de datos propios de PODIUM. La app mantiene la Activity, MediaSession, motor, bases, audio en segundo plano y controles existentes. No se importaron Modern, el motor del donante, sus proveedores, bases, credenciales, cuentas, actualizador ni su historial Git.

## Matriz de preferencias

| Opción en PODIUM | Clasificación y adaptación |
|---|---|
| `effects.equalizer` y bandas Basic/Intermediate/Advanced | Compartida. El bypass y las curvas se leen y escriben en Audio Lab. Los modos y sus frecuencias conservan el panel de Vintage. Las curvas paramétricas modernas sin nodos coincidentes se representan mediante su respuesta en esas frecuencias dentro del rango del panel. |
| Presets y edición de EQ | Compartida. OPUS recibe los nodos que selecciona el usuario; el indicador Vintage solo atribuye un preset si reconoce sus valores. Preamp y AutoEQ conservan su configuración de OPUS. |
| `crossfadeSeconds` | Compartida. Las opciones de PODIUM escriben segundos en el contrato de OPUS y seleccionan manual u Off. La lectura usa el modo de transición efectivo. Se conserva la preferencia de gapless y el motor no se modifica. |
| `setSoundEffect` | Compartida con diferencias de DSP. Car stereo usa el crossfeed de OPUS, 3D hall el preset Hall y 8D el procesador existente. Son los efectos de OPUS, con sus parámetros y respuesta propios. |
| `language` | Compartida. El selector de Vintage conserva inglés y español. La elección escribe el idioma de aplicación de OPUS. Vintage usa inglés como respaldo para otros idiomas del host. |
| `autoplay` | Compartida. Consulta `InfiniteQueueKey` y escribe mediante `PlayerConnection.setInfiniteQueueEnabled`. |
| `onlineRecommendations`, `avoidRepeats` | Sin un interruptor equivalente en OPUS. El servicio mantiene sus reglas actuales de recomendaciones y exclusión; queda pendiente la paridad de esos dos controles. |
| `onlineLyrics` | Se conserva el consentimiento de Vintage en su ámbito. Las letras en caché y embebidas se leen primero. Las peticiones autorizadas usan `LyricsHelper` de OPUS. |
| `stayInPodium` y control del reproductor externo | El host funciona con la sesión de OPUS. La gestión de la cuenta abre los controles nativos de OPUS. |
| Dispositivos de audio y volumen | El monitor presenta la salida Android efectiva. La rueda utiliza el volumen multimedia del sistema. |
| `appearance`, `preview`, `displayLight`, `shellReduceTransparency` | Exclusivas. Diseños, fondos, acabados y opacidad del display mantienen las preferencias originales del Shell. |
| `shellPlaybackLayout`, `nostalgicNowPlaying` | Exclusivas. Diseño y selección del panel Now Playing y de Spectrum. |
| `immersive`, `titleBarBattery`, `podiumKeyboard` | Exclusivas. Controlan la carcasa, el display y la entrada de texto de Vintage. |
| `startupSound`, `hapticProfile`, `clicks` | Exclusivas. Sonidos y respuesta táctil originales del dispositivo. |
| `volumeControl` | Mixta. Diseño y colocación exclusivos de Vintage y nivel multimedia efectivo de Android. |
| Tipografía y fondo de letras, fondos de imagen, guías, stickers, posiciones y recortes | Exclusivas. Cada familia conserva su almacenamiento local, recursos y flujo de edición. |
| `hideNowPlayingTray` | Compatibilidad heredada. Permanecen las reglas originales de visibilidad de la bandeja. |
| `modernLight`, tema moderno de PODIUM y selector de interfaz persistente de PODIUM | Exclusivas de Modern. OPUS mantiene su tema y abre en su interfaz habitual en un arranque nuevo. |

## Diferencias pendientes de validación

- El temporizador usa la instancia existente de OPUS. OPUS admite minutos y fin de la canción; el fin de álbum de PODIUM queda fuera de esa interfaz.
- La gestión de fuentes personalizadas, importación y cuenta se remite a las pantallas equivalentes de OPUS. El software update del donante queda excluido y conserva el comportamiento de OPUS.
- Spectrum y letras leen la señal real del AudioTap existente bajo demanda. Se necesita un dispositivo para validar la latencia visual frente al analizador con marcas de tiempo de PODIUM.
- La paridad visual, ajuste fino de rueda y táctil, continuidad audible, Bluetooth, persistencia tras actualización y prueba de firma frente a la instalación del usuario requieren Android en ejecución.

## Alcance por requisito

| Requisito | Resultado |
|---|---|
| V01 | Inventario de origen y dependencias completado. El listado separa copias, adaptaciones y exclusiones. |
| V02 | Código de carcasa, rueda, display, navegación, stickers, guías, teclado y efectos visuales trasladado. La comparación visual en dispositivo queda pendiente. |
| V03 | El adaptador enlaza con la sesión de OPUS. El modo puede cambiar sin crear o reconstruir una cola. Queda pendiente la comprobación en dispositivo con archivos locales y audio en línea. |
| V04 | Catálogo, biblioteca, listas, favoritos, historial, importación y cuenta conectados a OPUS con el alcance descrito arriba. La paridad con las integraciones específicas de PODIUM es parcial. |
| V05 | EQ, transición, autoplay e idioma vinculados a OPUS. Las diferencias de DSP y opciones sin equivalente constan en la matriz. |
| V06 | Se conserva el almacenamiento local del dispositivo Vintage y sus recursos. Pendiente la comprobación de persistencia tras cerrar y volver a abrir la aplicación en Android. |
| V07 | Acción «Modo Vintage» en Perfil, retorno desde la carcasa y Back de Android. La barra inferior de OPUS conserva su código. |
| V08 | Se conserva el identificador, firma, configuración de publicación y esquema de datos de OPUS. Se añadieron únicamente los permisos de descubrimiento de Bluetooth que solicita la pantalla original, con el alcance correspondiente a la versión de Android. |
| V09 | Workflow debug propio de la rama. Registra el SHA construido, comprueba la firma y sube el APK universal FOSS como artefacto. |

## Compatibilidad de bibliotecas

Navigation3 1.1.0, Backdrop 2.0.0-alpha03 y Shapes 1.2.0 conservan las APIs que usa la UI copiada con el Compose y Android Gradle Plugin vigentes en OPUS. Las versiones de PODIUM más recientes exigían Compose 1.12 y AGP 9.1. Se conserva LiteRT 2.3.0 para el recorte de fotos en el dispositivo. Su AAR incluye ARM64, ARM de 32 bits y x86-64. El recorte mediante este modelo requiere uno de esos ABI.

La validación estática comprobó 31 referencias a fuentes, sonidos e iconos, y la igualdad binaria de 13 recursos de stickers, 32 carátulas y el modelo de recorte. El modelo conserva SHA-256 `e24338a717c1b7ad8d159666677ef400babb7f33b8ad60c4d96db4ecf694cd25`. Las copias directas de las licencias conservan su espacio en blanco original.
