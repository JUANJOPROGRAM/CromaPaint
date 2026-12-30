using System.IO;
using System.Runtime.InteropServices;
using System.Text.Json;
using System.Windows;
using System.Windows.Interop;
using System.Windows.Media;
using Microsoft.Web.WebView2.Core;

namespace CromaPaint;

/// <summary>
/// Ventana de Windows que muestra la app de wwwroot con WebView2. Los archivos se sirven desde un
/// nombre interno: no hay servidor, no se abre ningún puerto y funciona sin conexión.
/// </summary>
public partial class MainWindow : Window
{
    private const string Host = "cromapaint.example";
    private static readonly string Data = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "CromaPaint");
    private static readonly string Placement = Path.Combine(Data, "ventana.json");

    private record Bounds(double Left, double Top, double Width, double Height, bool Maximized);

    public MainWindow()
    {
        InitializeComponent();
        RestorePlacement();
        SourceInitialized += (_, _) => UseTheme(ReadTheme());
        Loaded += async (_, _) => await StartAsync();
        Closing += (_, _) => SavePlacement();
    }

    private async Task StartAsync()
    {
        try
        {
            var environment = await CoreWebView2Environment.CreateAsync(null, Path.Combine(Data, "WebView2"));
            await Web.EnsureCoreWebView2Async(environment);
        }
        catch (WebView2RuntimeNotFoundException)
        {
            Fail("Falta un componente de Windows llamado WebView2. Instálalo desde la página de Microsoft y vuelve a abrir CromaPaint.");
            return;
        }
        catch (Exception error)
        {
            Fail($"No se pudo abrir CromaPaint.\n{error.Message}");
            return;
        }

        var core = Web.CoreWebView2;
        var updates = new Updates(Data, message => core.PostWebMessageAsJson(JsonSerializer.Serialize(message)), Close);
        core.SetVirtualHostNameToFolderMapping(Host, Path.Combine(AppContext.BaseDirectory, "wwwroot"),
            CoreWebView2HostResourceAccessKind.DenyCors);
#if !DEBUG
        core.Settings.AreDevToolsEnabled = false;
        core.Settings.AreDefaultContextMenusEnabled = false;
        core.Settings.AreBrowserAcceleratorKeysEnabled = false;
#endif
        core.Settings.IsStatusBarEnabled = false;
        core.Settings.IsPasswordAutosaveEnabled = false;
        core.Settings.IsGeneralAutofillEnabled = false;
        // Solo se muestra la propia app: nada de navegar fuera ni abrir ventanas.
        core.NavigationStarting += (_, e) =>
            e.Cancel = !(Uri.TryCreate(e.Uri, UriKind.Absolute, out var uri) && uri.Host == Host);
        core.NewWindowRequested += (_, e) => e.Handled = true;
        // Solo el micrófono, para preguntar con la voz, y solo a la propia app. Windows puede negarlo en Privacidad.
        core.PermissionRequested += (_, e) =>
            e.State = e.PermissionKind == CoreWebView2PermissionKind.Microphone
                && Uri.TryCreate(e.Uri, UriKind.Absolute, out var from) && from.Host == Host
                ? CoreWebView2PermissionState.Allow : CoreWebView2PermissionState.Deny;
        core.WebMessageReceived += (_, e) =>
        {
            switch (e.TryGetWebMessageAsString())
            {
                case "light": UseTheme(true); SaveTheme(true); break;
                case "dark": UseTheme(false); SaveTheme(false); break;
                case "update:hello": _ = updates.HelloAsync(); break;
                case "update:check": _ = updates.CheckAsync(); break;
                case "update:install": _ = updates.InstallAsync(); break;
            }
        };
        core.Navigate($"https://{Host}/index.html");
    }

    private void Fail(string message)
    {
        Web.Visibility = Visibility.Collapsed;
        Problem.Text = message;
        Problem.Visibility = Visibility.Visible;
    }

    private void RestorePlacement()
    {
        try
        {
            if (!File.Exists(Placement) || JsonSerializer.Deserialize<Bounds>(File.ReadAllText(Placement)) is not { } saved) return;
            // Si el monitor donde estaba ya no existe, se queda centrada.
            var screen = new Rect(SystemParameters.VirtualScreenLeft, SystemParameters.VirtualScreenTop,
                SystemParameters.VirtualScreenWidth, SystemParameters.VirtualScreenHeight);
            if (!screen.Contains(new Point(saved.Left + 60, saved.Top + 20))) return;
            WindowStartupLocation = WindowStartupLocation.Manual;
            (Left, Top, Width, Height) = (saved.Left, saved.Top, Math.Max(saved.Width, MinWidth), Math.Max(saved.Height, MinHeight));
            if (saved.Maximized) WindowState = WindowState.Maximized;
        }
        catch (Exception error) when (error is IOException or JsonException or UnauthorizedAccessException)
        {
            // Un archivo dañado no debe impedir abrir la app.
        }
    }

    private void SavePlacement()
    {
        try
        {
            var b = RestoreBounds;
            if (b.IsEmpty) return;
            Directory.CreateDirectory(Data);
            File.WriteAllText(Placement, JsonSerializer.Serialize(
                new Bounds(b.Left, b.Top, b.Width, b.Height, WindowState == WindowState.Maximized)));
        }
        catch (Exception error) when (error is IOException or UnauthorizedAccessException) { }
    }

    // Se recuerda el último tema para que la ventana no destelle al abrir.
    private static readonly string Theme = Path.Combine(Data, "tema.txt");

    private static bool ReadTheme()
    {
        try { return File.Exists(Theme) && File.ReadAllText(Theme) == "light"; }
        catch (Exception error) when (error is IOException or UnauthorizedAccessException) { return false; }
    }

    private static void SaveTheme(bool light)
    {
        try { File.WriteAllText(Theme, light ? "light" : "dark"); }
        catch (Exception error) when (error is IOException or UnauthorizedAccessException) { }
    }

    private void UseTheme(bool light)
    {
        var gray = (byte)(light ? 0xEC : 0x16);
        Background = new SolidColorBrush(Color.FromRgb(gray, gray, gray));
        Problem.Foreground = light ? Brushes.Black : Brushes.WhiteSmoke;
        Web.DefaultBackgroundColor = System.Drawing.Color.FromArgb(gray, gray, gray);
        var handle = new WindowInteropHelper(this).Handle;
        var on = light ? 0 : 1;
        _ = DwmSetWindowAttribute(handle, 20, ref on, sizeof(int)); // DWMWA_USE_IMMERSIVE_DARK_MODE
        var color = gray * 0x010101;
        _ = DwmSetWindowAttribute(handle, 35, ref color, sizeof(int)); // DWMWA_CAPTION_COLOR (Windows 11)
    }

    [DllImport("dwmapi.dll")]
    private static extern int DwmSetWindowAttribute(IntPtr window, int attribute, ref int value, int size);
}
