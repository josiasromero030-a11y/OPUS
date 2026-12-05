# OPUS · refinamientos de IA 2

Base OPUS main `c594d0ae7f57dc21c1151de4257775a81bac800f`. Referencia del Spectrum clásico de PODIUM `2eb5018be32e83df75d5db88c1df145faeeb10c4`. El paquete aportó 11 capturas del estado previo, con A10 y A11 idénticas.

| Requisito | Implementación y verificación |
|---|---|
| R01 | El sink existente entrega PCM y la marca temporal anterior a los efectos al analizador original `PcmSpectrum`. Ventana Hann de 1024 muestras, dos grupos de canales, 32 bandas de 45 Hz a 15 kHz o el límite de muestreo, y lectura por posición. El Spectrum clásico usa la cadencia aproximada de 32 ms, la proyección y las envolventes de PODIUM. La pausa decae en 800 ms y un salto invalida las bandas de la ventana anterior. Se descarta el respaldo visual basado en dibujar bandas a partir de RMS. El test compara todos los valores de las 32 bandas con el donante a 93,75 Hz, 468,75 Hz y 6 kHz, incluyendo canales en contrafase. Otro test cubre silencio, salto y suscripción. El Spectrum moderno utiliza su analizador anterior. |
| R02 | El parser anterior lanza `StackOverflowError` en JDK 21 ante 12 000 marcas consecutivas. Ahora se leen de forma iterativa y las letras se procesan fuera del hilo de interfaz. El test conserva las palabras y sus tiempos. `Path.approximate` requiere API 26 y el mínimo de OPUS es 24. En 24–25 se traza el mismo contorno con `PathMeasure`. Los fondos y las dos representaciones esperan dimensiones válidas durante los cambios de pantalla. Se conserva la cancelación y el manejo anterior de errores de carga. Esas dos vías de fallo de código están identificadas. La excepción concreta en el teléfono del usuario todavía requiere Logcat. |
| R03 | El primer fotograma inicia el reloj monótono y el sonido ya cargado. El GIF solicita redibujos en sus propios límites de fotograma y muestra el último fotograma antes de revelar el menú. Se conserva la reducción de movimiento. En arranque Vintage se difieren la escena de Moderno y el análisis de portada. El arranque Moderno utiliza el color de respaldo hasta poder muestrear el arte después de la entrada. Los enlaces directos y el retorno pueden inicializar la navegación de Moderno. Se verificaron los atrasos de las 92 imágenes, 600 × 756 y 3.700 ms, y los hashes originales. La comprobación de tiempos y cuadros en Android está en el workflow. |
| R04 | Barra inferior y minirreproductor comparten el cristal existente. El tinte pasa de 0,63 a 0,57 en oscuro y a 0,55 en claro. La base queda en 0,94. Se conserva la cadena de desenfoque y muestreo, los contornos y los paneles completos. |
| R05 | La paleta ambiental agrupa matices en rangos solapados, pondera cobertura y selecciona píxeles reales. Un acento pequeño pierde prioridad frente a una familia cromática extensa. Las pruebas incluyen rojo, azul con rosa de acento, verde, morado, rosa pastel, monocromo y transparencia. Los degradados y el cálculo de legibilidad mantienen su composición. |
| R06 | Los grupos de Módulos, la lista de fuentes y sus estados vacíos usan la superficie neutra en claro junto con los colores de contenido. En Discord, los bloques propios y sus subcampos usan los niveles neutros existentes. Las imágenes, iconos de proveedores y colores reales de un perfil conectado siguen siendo sus recursos originales. |
| R07 | La superficie común de filas de hojas, los subgrupos de ajustes, el gestor de dispositivos, los selectores de importación e inicialización y los bloques auxiliares de almacenamiento reutilizan `OpusPanel` en claro. Los subgrupos conservan su separación con el divisor de OPUS. |
| R08 | Se revisaron también las fichas y diagnósticos de módulos, botones de dispositivos, remoto, progreso y letras de las tarjetas de proveedores, presentaciones de Discord, títulos, enlaces e iconos. En una superficie clara `#E8E8E8`, el contraste WCAG es 15,62:1 para `#0B0F1A`, 6,35:1 para `#475366` y 5,71:1 para el enlace `#1C4DCE`. En `#1B1B1D`, blanco da 17,20:1 y `#AAAAAE` da 7,43:1. Son cálculos sobre colores opacos. La comparación de fondos musicales en ejecución y los controles desactivados requieren validación visual. |
| R09 | Marca visible de Discord, vista previa, espaciado de prefijos, botón del proyecto, textos del sistema, notificaciones, accesibilidad y locales. Se adaptan valores históricos que coinciden con las plantillas predeterminadas. El texto personalizado se conserva. Quedan los créditos de Mochy Music y PODIUM, los nombres de formatos heredados, rutas de copias, identificadores, nombres del protocolo, datos de usuario y enlaces de terceros. |

## Reproducción de las pruebas

```sh
./gradlew :app:compileArm64FossDebugKotlin :app:testArm64FossDebugUnitTest \
  --tests 'app.podium.opus.*' \
  --tests 'com.mochyy.mochymusic.ui.theme.OpusAppearanceTest' \
  --no-configuration-cache
```

El workflow ejecuta los mismos filtros para Universal FOSS, ensambla el APK, verifica sus recursos, estructura y firma, e informa por separado la suite Crossmix. La aserción de duración de Filter sweep ya fallaba en la base. La prueba Android intenta instalar ambos APK consecutivamente en un emulador aislado, registra arranques y datos de cuadros con los mismos ajustes y busca Letras al reproducir una pista local sintética con texto embebido. Los resultados del dispositivo del usuario, streaming autenticado, Bluetooth, medidas acústicas y el cambio de firma requieren comprobación por separado.

- GIF SHA-256 `fd39469148d4337463d5565d3bd9fa3f190b039926d64dfbf29f24d171685fbb`.
- Sonido SHA-256 `723225d8aa8c08afa13db5341431af91be5f5107c40e54e91168ea33327a593e`.
- Donante `player/service/src/main/kotlin/app/podium/player/service/PcmSpectrum.kt` preservado byte a byte. La proyección visual original se usa con el PCM de OPUS. La integración conserva el motor, los identificadores, la base de datos, el icono y la configuración de firma de OPUS.
