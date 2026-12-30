# CromaPaint

Aprende teoría del color tocando: un círculo cromático, mezclas que se comportan como pintura de verdad y una guía para pintar tus propias fotos paso a paso.

| Dónde | Cómo |
|---|---|
| **Windows 10 y 11** | Descarga `CromaPaint-Windows-….exe` en [Descargas](https://github.com/JUANJOPROGRAM/CromaPaint/releases/latest) |
| **Android 9 o posterior** | Descarga `CromaPaint-Android-….apk` en [Descargas](https://github.com/JUANJOPROGRAM/CromaPaint/releases/latest) |
| **iPhone, iPad y navegador** | Abre [cromapaint.pages.dev](https://cromapaint.pages.dev). En el iPhone: Safari → Compartir → Añadir a pantalla de inicio |

## Qué puedes hacer
- **Círculo:** ver complementarios, análogos, tríadas y otras armonías, con ejemplos y consejos.
- **Mezclar:** combinar hasta cuatro colores en distintas proporciones, o pintar uno encima de otro, con la capa de abajo fresca o seca.
- **Pintar:** convertir tu foto en un dibujo y pintarla por capas con óleo, acrílico, acuarela, lápices o rotuladores. Puedes acercar el cuadro, y cada color señala qué zona toca, cómo se mezcla y cómo se hace de verdad.
- **Aprender:** lecciones cortas con ejemplos y una pregunta final.
- **Preguntar:** un asistente que responde dudas de color y pintura. Escríbele o háblale con el micrófono.

Funciona sin conexión, salvo el asistente, que envía tu pregunta, escrita o grabada, a una IA de Cloudflare. Tus fotos no salen del dispositivo.

## Al instalar
Los instaladores no llevan una firma comercial. Windows puede mostrar «Windows protegió su PC» (Más información → Ejecutar de todas formas), y Android pedirá permiso para instalar aplicaciones de esta fuente.

## Cómo se calculan las mezclas
Cada color se convierte en una curva de reflectancia y se mezcla con el modelo de Kubelka-Munk, el que se usa para estudiar pigmentos. Por eso amarillo y azul dan verde. Es una aproximación para aprender: tus tubos pueden dar resultados algo distintos.

## Código
- [`web/`](web): JavaScript sin dependencias. Contiene el motor de color y los textos que comparten las tres apps.
- [`android/`](android): Kotlin y Jetpack Compose.
- [`windows/`](windows): WPF y WebView2, con la web dentro.
