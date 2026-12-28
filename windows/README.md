# CromaPaint para Windows

Ventana WPF (.NET 10) que muestra la app web con WebView2. Funciona sin conexión y las fotos no salen del equipo.

- `src/`: la app de Windows. `src/wwwroot/` es una copia de la web: no la edites aquí.
- `sincronizar-web.ps1`: trae los cambios desde `E:\Proyectos Web\CromaPaint\app` y genera el icono.
- Compilar y abrir: `dotnet run --project src`
- Crear la versión para usar: `dotnet publish src -c Release -o publicado`. Abre `publicado\CromaPaint.exe`.

El equipo necesita .NET 10 Desktop Runtime y WebView2 (Windows 11 ya trae WebView2).
