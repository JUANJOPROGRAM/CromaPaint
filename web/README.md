# CromaPaint web

App para aprender teoría del color: círculo cromático, mezcla de pigmentos, guía de pintura a partir de una foto y lecciones. Es una PWA: también se instala en iPhone.

- `npm start` abre http://localhost:5180
- `npm test` comprueba el motor de color y los contenidos.
- `npm run golden` regenera los valores con los que Android comprueba su copia del motor.
- `app/` es lo que se publica, tal cual. `publicar.ps1` pasa las pruebas y la sube a Cloudflare Pages.

Los textos están en `app/data/content.json` y los comparten las tres apps. Al cambiarlo, cópialo a `app/src/main/assets/` de Android y ejecuta `sincronizar-web.ps1` en la app de Windows.

## En el iPhone
Abre https://cromapaint.pages.dev en Safari → Compartir → Añadir a pantalla de inicio.
