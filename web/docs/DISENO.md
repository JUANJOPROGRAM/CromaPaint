# CromaPaint: diseño común

Para principiantes que quieren entender la teoría del color. Regla general: **primero tocar, después leer.** Cada pantalla empieza con algo que se mueve y debajo explica en una o dos frases qué ha pasado.

## Aspecto
- Estilo iOS 26 con Liquid Glass. Tema oscuro **neutro** (sin tinte: el fondo no debe alterar cómo se ven los colores): fondo `#161616`, superficie `#222222`, superficie alta `#2e2e2e`, texto `#f5f5f5`, secundario `#b4b4b4` (mínimo 4,5:1), separadores `rgb(255 255 255 / .1)`.
- El único color de la interfaz es **el que el usuario tiene elegido**: `--accent` sale del color activo del círculo (aclarado hasta que se lea sobre el fondo). No hay azul de marca, ni degradados decorativos, ni emojis.
- Letra del sistema (`-apple-system, "SF Pro Text", "Segoe UI Variable", system-ui`). Título grande de 34/41 en negrita que al desplazar se convierte en título pequeño en la barra superior. Cuerpo 17, secundario 15, nada por debajo de 13 (salvo etiquetas de la barra, 11).
- Radios: tarjetas 26, controles 16, píldoras completas. Espacios en múltiplos de 4; margen lateral 20.
- **El cristal solo flota:** barra de pestañas, botones circulares de la barra superior, hoja modal, etiqueta central del círculo y controles sobre la foto. Las tarjetas de contenido son superficies lisas. Nunca cristal dentro de cristal.
- Zona táctil mínima 44. Respeta reducir movimiento y reducir transparencia, foco visible, lectores de pantalla.
- Nada depende solo del color: cada muestra lleva su nombre.

## Navegación
Cuatro pestañas en la barra flotante inferior: **Círculo, Mezclar, Pintar, Aprender**. En pantallas de 900 px o más: contenido a dos columnas (lo que se toca a la izquierda y fijo, la explicación a la derecha), ancho máximo 1120, y la barra flotante centrada con 440 px como mucho.
Arriba a la derecha, botón de ajustes: hoja con el deslizador del cristal (Opaco / Translúcido), «Volver a ver la bienvenida» y «Cómo se calculan las mezclas» (texto breve: Kubelka-Munk, aproximación; tus tubos pueden variar).
Primera vez: bienvenida de 3 pasos que se puede saltar (1 Elige un color del círculo · 2 Mézclalo y mira qué pasa · 3 Sube una foto y píntala paso a paso).

## 1. Círculo
- Círculo grande de 12 porciones con 4 anillos, de fuera a dentro: **puro, con blanco, apagado (con su complementario), con negro**. Cada anillo se calcula con `mix`. Separación fina entre porciones.
- Se arrastra con el dedo para girar la selección (se ajusta a la porción más cercana al soltar), se toca una porción o se usan las flechas del teclado.
- Sobre él, la figura de la armonía activa (línea, triángulo, cuadrado, arco) une los colores; los que no participan se atenúan un poco. La figura gira con un muelle suave.
- Centro: etiqueta de cristal con el nombre del color elegido.
- Debajo, selector horizontal con las 6 armonías. La tarjeta muestra también su ángulo (`angle`). Luego una tarjeta con las muestras grandes de esa armonía con sus nombres y tres frases con título: **Juntos** (`see`), **Mezclados** (`mixed`, con la muestra real de la mezcla al lado) y **Consejo** (`use`). Botón principal: «Mezclar estos colores» → abre Mezclar con ellos.
- Ficha del color: tipo (primario…), temperatura, cómo se consigue (`made`) y su complementario.

## 2. Mezclar
Selector de dos segmentos: **En la paleta** | **En el lienzo**.
### En la paleta
- Gran mancha del resultado con su nombre. Debajo, entre 2 y 4 pinturas, cada una con muestra, nombre, deslizador de 0 a 10 partes y quitar. Una barra de proporción muestra cuánto hay de cada una. «Añadir color» abre una hoja: los 12 del círculo, blanco y negro.
- Frase viva **«Qué está pasando»**, según la mezcla: si hay complementarios (se apagan), análogos (siguen limpios), tres primarios (marrón), blanco, negro; y quién domina.
- Tira «Si cambias la cantidad»: con 2 colores, 7 muestras de 6:1 a 1:6 que se pueden tocar. Con 3 o 4 no aparece.
- «Prueba esto»: los `mixPresets`.
### En el lienzo
- Elige primero **Debajo** y **Encima** (con botón para intercambiar). Selector **Fresco | Seco**, con su explicación (`layerIntro`).
- Lienzo donde se pinta con el dedo: el color de abajo ya ocupa el centro y deja un margen blanco, para ver el de encima también sobre blanco. Cada píxel guarda cuánta pintura hay de encima (0..1); dos tablas de 64 colores (sobre la base y sobre blanco) dan el color: seco = `glaze(base, top, t*t*5)`, fresco = `mix` de base 1 - 0,85t y encima 0,85t (sobre blanco, siempre `mix` de blanco (1-t)² y encima 1-(1-t)²). Pincel suave con textura de cerdas. Insistir acumula pintura.
- Botones: tamaño del pincel (3), limpiar. Se abre con una pincelada de ejemplo ya hecha, para que se entienda.
- Debajo, comparación fija de los dos órdenes: «A y luego B» y «B y luego A», con la capa fina y con la capa gruesa.

## 3. Pintar (guía con tu imagen)
- Vacía: explica en una frase qué hace, botón «Elegir una foto», y «Probar con un ejemplo» (paisaje dibujado por código, sin descargar nada). Nota: «La foto no sale de tu dispositivo.» En escritorio admite arrastrar y pegar.
- Con foto: imagen grande arriba (fija al desplazar), que cambia con la vista del paso. Mantener pulsado muestra el original. Progreso «Paso 2 de 7», anterior y siguiente, y deslizar para cambiar.
- Cada paso: título, instrucciones numeradas (`how`) y «Por qué» (`why`).
- Paleta de la imagen: por cada color, muestra, nombre, porcentaje y receta en partes («4 partes de blanco · 1 parte de siena tostada») con la muestra de lo que da esa mezcla. Selector «Mis pinturas»: **Básicas** (4) | **Completas** (8). Si `error` > 6: «Con estas pinturas te quedarás cerca, pero no igual».
- Tocar cualquier punto de la foto da el color y la receta de ese punto.
- En el paso `base` la paleta enseña el color de base de cada mancha (`underpaint`).

## 4. Aprender
- Lecciones agrupadas por nivel, con minutos y marca de completada; progreso «3 de 8».
- Lección a pantalla completa: bloques de texto (`**negrita**`), demostraciones que se tocan y consejos. Al final la pregunta: responde al momento, explica el porqué y permite repetir. Acertar la completa. Botón «Siguiente lección».
- `glossary`: al final de la pestaña, plegado, con buscador no hace falta. Cada término, sus sinónimos (`also`) y su definición.
- Demostración `venn`: tres círculos que se tocan y se solapan. `kind: luz` (R, V, A → blanco, sobre negro, `mix-blend-mode: screen`) y `kind: tinta` (cian, magenta, amarillo → casi negro, sobre blanco, `multiply`). Cada zona con su nombre.
- En `mix`, `a` y `b` pueden ser colores del círculo, pinturas, `blanco` o `negro`.
- Demostraciones: `swatches`, `mix` (deslizador de a hacia b), `harmony` (círculo pequeño), `layers` (muestras de capa fina a gruesa), `contrast` (dos fondos y centros iguales, con un interruptor que quita los fondos para comprobar que es el mismo color).

## Textos
Tuteo, frases cortas, sin tecnicismos sin explicar. «Partes», nunca porcentajes, al hablar de mezclas. Botones que dicen lo que hacen.


---

# Versión 1.1: taller de pintura, temas y navegación (manda sobre lo anterior)

## Temas
Automático (sigue al sistema, de partida), Claro y Oscuro, en Ajustes → Apariencia. Se guarda. Fondos siempre neutros para no engañar al ojo.

| | Oscuro | Claro |
|---|---|---|
| Fondo / superficie / alta | #161616 / #222222 / #2E2E2E | #ECECEC / #FFFFFF / #E6E6E6 |
| Texto / secundario / sobre cristal | #F5F5F5 / #B4B4B4 / #FFFFFF | #171717 / #575757 / #171717 |
| Segmento elegido | #555555 | #FFFFFF |

El color de acento es el color elegido en el círculo, aclarado (oscuro) u oscurecido (claro) hasta contraste 4,6.
Cristal en claro (niveles 0/50/100): velo blanco 0,90/0,58/0,36, claridad del velo 0,98/1/1, apagado 0; desenfoque y fuerza, los de siempre.

## Navegación
- Ancho >= 900: barra lateral de cristal flotante (232, margen 16, radio 30) con marca, cuatro secciones, cambio claro/oscuro y Ajustes. Detrás asoma una rueda de color grande que gira con el color elegido: es lo que el cristal dobla. La marca de la sección viaja con el muelle 320/0,72.
- Menos de 900: barra inferior. Dentro del taller se oculta: se sale con la X.

## Pintar: se pinta, no se lee
**Entrada:** un cuadro que se pinta solo por capas; «Pinta tu foto»; Elegir una foto; tres ejemplos dibujados por la app.
**Taller:** el fondo es la propia foto muy desenfocada (44, opacidad 0,42). Arriba, el camino Mira · Base · Color · Sombras · Luces · Listo (se puede tocar). Después, el lienzo con tres botones de cristal (ver foto mientras se mantiene, borrar capa, salir). Debajo (o a la derecha en ancho), un solo panel de cristal con una frase, los pocillos numerados y la mezcla en gotas.
- **Mira:** deslizador Foto ↔ Luces y sombras. Tocar la foto da la mezcla de ese punto.
- **Capas:** lienzo en blanco con el dibujo. La zona del color elegido se ve rayada; cada zona lleva su número. Se pinta arrastrando y la pintura no se sale; con el 70 % cubierto, la zona se completa sola desde el dedo y salta al color siguiente. Tocar otra zona cambia a su color; tocar la zona elegida, o «Rellenar», la completa. Siempre se puede pasar a la capa siguiente.
- **Listo:** comparar con la foto (deslizador o arrastrando), Repetir (el cuadro se pinta solo), Guardar, Pintar otra.
- Los pasos completos y el porqué están en la hoja «Cómo hacerlo en mi lienzo».
Textos en `content.json` → `studio`. Capas en `guide.js` → `buildStages`; pincel en `painter.js`.


---

# Versión 1.2: fidelidad, materiales y fluidez (manda sobre la 1.1)

## Motor (`studio.js`, sustituye a buildStages de guide.js)
Análisis a 480 px; zonas, bordes y detalles a tamaño grande (1280 en ordenador, 960 en móvil). Hasta 14 colores.
Cinco capas: base, color, sombras, luces y **detalles**. Al terminar, el cuadro es la foto con una textura leve del material (diferencia media menor que 4 de 255; hay prueba).
Materiales y soportes en `data/tecnicas.json`, con pasos, truco, error típico y porqué de cada capa. En óleo y acrílico la base es el color contrario; en acuarela, lápices y rotuladores es una capa clara del propio color.

## Pintar
- **Mira:** elegir material (bola de muestra pintada de verdad) y soporte. Botón «Entrecerrar los ojos» para ver luces y sombras.
- **Pincel:** cada pincelada descubre la imagen ya pintada con la huella del material. Rellenar es una pasada en zigzag con un pincel que se ve moverse.
- **Lección bajo el cuadro:** muestra animada del gesto, paso a paso, truco, si algo sale mal, por qué funciona y lo propio de esa imagen. En «Mira», colores y materiales; en «Listo», resumen para hacerlo de verdad.
- **Mezclas según material:** partes (óleo, acrílico), partes con agua (acuarela), capas (lápices), pasadas (rotuladores).

## Fluidez
- Nada animado de forma continua. Se anima solo opacidad y posición.
- Filtros de cristal solo en piezas pequeñas (barra inferior, botones, centro del círculo). La barra lateral lo dibuja en WebGL y solo cuando algo cambia; panel y hojas llevan velo, porque detrás ya está desenfocado.
- El trabajo por píxeles va en el worker. Medir con ventana 1600x900 a 1,5x: ningún estado por debajo de 60 fps.

---

# Versión 1.3: acercar, saber qué toca y ganar sitio (manda sobre las anteriores)

## Qué toca pintar
- Cada color se divide en **trozos** (`isles` en `studio.js`): como mucho 8, y las motas no cuentan; se completan solas al acabar los demás.
- El color elegido se ve con **rayas de su propia pintura** y contorno oscuro. **Todo lo demás queda bajo un velo claro** (botón «Solo mi zona» para quitarlo).
- Solo hay números del color elegido, uno por trozo; con más de 3 trozos son puntos.
- Tarjeta «ahora»: muestra del color, su nombre y cuántas zonas faltan.
- Cada trozo se completa al cubrir el 70 %. Un toque en un trozo rayado rellena solo ese trozo. Un toque en otra zona cambia de color; **empezar un trazo fuera ya no cambia de color**.

## Acercar (`zoom.js`)
- Pellizco y dos dedos para mover; rueda del ratón; botones −, + y %; teclas +, −, 0 y flechas. Hasta 5 aumentos.
- Diana: lleva al siguiente trozo que falta. Con el cuadro acercado, al cambiar de color la vista va sola a la zona nueva si no se ve.
- Al acercar, el pincel es más fino (radio dividido por aumento^0,8). Al completar la capa se vuelve al cuadro entero.
- En el móvil los mandos van en una fila bajo el cuadro: nada lo tapa.

## Barra lateral deslizable
Botón en su cabecera, arrastre hacia la izquierda para guardarla, y botón o arrastre desde el borde para sacarla. Se recuerda.

## Cristal en Safari y Firefox (`mirror-glass.js`)
Esos navegadores no doblan el fondo. Se vuelve a dibujar en un lienzo lo que cae bajo el cristal y WebGL aplica la misma lente. Si falla o cuesta más de 11 ms por fotograma, queda el desenfoque normal. Para probarlo en Chrome: `?cristal=propio`.

## Recetas
Con 4 colores y error mayor que 4, se prueba con los cuatro y hasta 32 partes.

## Bordes suaves (1.3.1)
Las zonas se redondean con la mayoría de 5 x 5 en sus fronteras y la imagen de cada capa se suaviza solo ahí. La silueta de las rayas y el recorte de la pintura llevan borde gradual (`cover`), no de un píxel. Al completar una capa se pone la imagen calculada, para que las uniones sean exactas.

## Versión 1.5: el estudio
El usuario probó el efecto genio y la barra de pasos del móvil (1.4) y no le gustaron. Esto es lo que vale.

**Entrada.** La portada se atenúa mientras se prepara la imagen. Después aparece un lienzo en blanco y la foto se pinta en él a brochazos: cinco pasadas anchas de lado a lado, alternando el sentido, con 34 cerdas cada una y el pincel delante (`js/reveal.js`, 1500 ms). El resto de piezas entra a la vez. Mientras dura no se calculan capas. Con «reducir movimiento», aparece sin más.

**Pantallas grandes (900 px o más).** Sin desplazamiento de página. Barra lateral | mesa | dos paneles de 360 px.
- Mesa: el cuadro en el centro; al acercar ocupa toda la mesa y pasa por debajo de los mandos. Arriba, la línea de progreso; a la izquierda, las herramientas en vertical; abajo a la derecha, el zoom.
- A la derecha, arriba el paso (capa, colores, qué pintar, mezcla y botones siempre visibles) y abajo «Consejos y trucos», con su propio desplazamiento.
- La lente de los mandos solo trabaja con el cuadro acercado (`.near`): si no, no hay nada que doblar y cuesta la mitad de los fotogramas.

**Pantallas pequeñas.** La imagen es la protagonista: centrada, lo más grande que quepa, en una pantalla de 100svh. Todo lo demás flota encima en círculos sueltos, nunca en una barra.
- Arriba, las herramientas (44 px): ver la foto, solo mi zona, rehacer, ir a lo que falta, zoom actual (solo si está acercado), otra foto; a la derecha, ajustes.
- Bajo el cuadro: color y qué pintar con «Rellenar», y la fila de colores. En «Mira», el material y el soporte; en «Listo», la comparación con Repetir y Guardar.
- Abajo, fijos, tres círculos de cristal de 54 px: atrás y adelante a la izquierda, ⋯ a la derecha. Adelante se rellena con el color de acento al terminar la capa.
- ⋯ despliega hacia arriba los siete pasos, cada uno un círculo de cristal con su nombre al lado; salen del botón uno tras otro con un rebote. El actual va relleno y los hechos llevan un punto. Se cierra al elegir, al tocar fuera o con Escape.
- En el centro, el paso y «Mezcla y consejos», que baja hasta la mezcla y los consejos. También se llega deslizando; los tres círculos siguen a mano.
- Con el cuadro acercado llena la pantalla y un velo separa los mandos. Al pintar, los mandos se atenúan.

**Cristal propio (iPhone, 1.5.1).** Nunca se retira para siempre. Si va lento, se dibuja menos a menudo (una cuarta parte del tiempo como mucho, y casi nada mientras se pinta). Si iOS le quita la memoria a WebGL, se rehace; mientras tanto queda el desenfoque del navegador. Al salir del cuadro se sueltan sus lienzos (`Painter.release`).

## Versión 1.6: Comparar y actualizaciones
**Mezclar → Comparar.** Dos mezclas lado a lado, con las muestras tocándose y el color de partida encima.
- Objetivos: Oscurecer (complementario o negro), Aclarar (blanco o amarillo), Apagar (contrario o vecino) y Libre (las cuatro pinturas a elección). Todo se puede cambiar.
- Un solo control mueve las dos: de 0 a 10 partes por cada 10 del color de partida.
- «Misma cantidad» o «Misma claridad». Con la segunda se busca cuánto hay que añadir en la mezcla 2 para igualar la claridad de la 1: así solo queda la diferencia de tono.
- «Qué cambia» sale siempre del cálculo (`js/compare.js`), nunca de una frase fija: el negro no siempre queda más gris ni el complementario siempre oscurece.
- Bola con la mezcla en la sombra (o en la luz, si aclara) y escala de menos a más.

**Actualizaciones.** En la web no hacen falta. En Windows y Android la app pregunta a GitHub, como mucho una vez al día, cuál es la última versión; avisa, descarga, comprueba la huella SHA-256 e instala. También a mano, en Ajustes. No se envía ningún dato del usuario. Los archivos de cada publicación deben llamarse `CromaPaint-Windows-X.Y.Z.exe` y `CromaPaint-Android-X.Y.Z.apk`.

**Lienzo (1.6.1).** Los dos colores se mezclan de verdad (`js/wet.js`).
- Fresco: el pincel lleva pintura, recoge la de abajo, la arrastra y se ensucia. «Solo mezclar» usa el pincel limpio: no añade, solo reparte.
- Seco: lo de abajo no se mueve; cada pasada suma una capa transparente.
- «Presión» (Suave, Media, Fuerte) cambia cuánta pintura se intercambia o el grosor de cada pasada. Un lápiz con presión, además, la aplica en cada punto.
- Bajo el lienzo se lee qué ha salido donde se acaba de pintar: nombre del color y proporción.

**Centrado.** En Pintar, los mandos de abajo van centrados en la pantalla también en tablet, y el texto entre los círculos se centra respecto a la pantalla, no respecto al hueco libre.

## Versión 1.7: asistente de color
- **Botón flotante** de cristal: un bocadillo con los tres primarios como puntos. En el móvil va encima de la barra, a la derecha; desde 640 px, en la esquina. En el taller de Pintar no flota: está en el menú ⋯ y, en pantallas grandes, en la barra lateral.
- **Conversación:** hoja de cristal en el móvil; ventana en la esquina desde 900 px, que deja seguir usando la app. El campo de texto es cristal con refracción y el texto pasa por debajo.
- **Respuestas ordenadas:** una frase que contesta, una o dos secciones con título y lista, y un truco. Al llegar, la conversación se queda en la pregunta para leer desde el principio.
- **Mientras piensa,** los tres primarios se juntan y sale su mezcla. Cada color que se nombra lleva su muestra delante.
- **Las mezclas las calcula el motor de la app,** no la IA, y se abren en Mezclar.
- **Servicio:** `functions/api/color.js` (Pages Function) y `server/ask.js`. Gemma 4 en Workers AI, plan gratuito: 10.000 unidades al día para todos, unas 12 por pregunta. Si en 7 segundos no contesta, se pide también a GLM 4.7 Flash y gana la más rápida. Límite por persona: 40 al día y 6 por minuto, con una huella de la IP que caduca sola. No se guarda la conversación.
- **Solo color y pintura:** las instrucciones llevan datos del círculo, la mezcla calculada y las lecciones que tienen que ver con la pregunta.

## Versión 1.8: preguntar con la voz
- **Icono del asistente:** el círculo cromático hecho bocadillo. La silueta queda quieta y los colores giran dentro al pasar por encima. En la bienvenida sale grande; en la cabecera, solo cuando ya hay conversación.
- **Botón junto al contenido:** desde 900 px va por fuera de la columna, a 20 px, si cabe. Si no, a 24 px del borde.
- **Un solo botón en el campo:** micrófono con el campo vacío, enviar con texto o grabando, parar mientras contesta.
- **Grabar:** la onda sigue la voz de verdad. ✕ cancela; enviar la pasa a texto y pregunta. Máximo 30 segundos. Al cerrar o salir de la app se suelta el micrófono.
- **Servicio:** `functions/api/voz.js`, con Whisper en Workers AI (unas 47 unidades por minuto de audio, del mismo cupo gratuito). El audio va en WAV de 16 kHz y no se guarda. Límite por persona: 40 al día y 8 por minuto.
