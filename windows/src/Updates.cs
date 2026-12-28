using System.Diagnostics;
using System.IO;
using System.Net.Http;
using System.Reflection;
using System.Security.Cryptography;
using System.Text.Json;

namespace CromaPaint;

/// <summary>
/// Busca versiones nuevas en las publicaciones de GitHub, descarga el instalador, comprueba su huella
/// y lo ejecuta. No envía ningún dato: solo pregunta cuál es la última versión.
/// </summary>
public sealed class Updates(string folder, Action<object> tell, Action quit)
{
#if PRUEBA
    private const string Feed = "http://localhost:5199/latest.json";
    private const string Origin = "http://localhost:5199/";
#else
    private const string Feed = "https://api.github.com/repos/JUANJOPROGRAM/CromaPaint/releases/latest";
    private const string Origin = "https://github.com/JUANJOPROGRAM/CromaPaint/releases/download/";
#endif
    private const long Largest = 400L << 20;
    private static readonly HttpClient Http = MakeClient();
    private readonly string downloads = Path.Combine(folder, "actualizaciones");
    private readonly string stamp = Path.Combine(folder, "ultima-busqueda.txt");

    private sealed record Found(Version Version, string Url, string Hash, long Size);
    private Found? found;
    private bool busy;

    public static Version Current { get; } = Trim(Assembly.GetExecutingAssembly().GetName().Version ?? new Version(0, 0, 0));

    private static Version Trim(Version v) => new(v.Major, v.Minor, Math.Max(v.Build, 0));

    private static HttpClient MakeClient()
    {
        var client = new HttpClient { Timeout = TimeSpan.FromMinutes(20) };
        client.DefaultRequestHeaders.UserAgent.ParseAdd("CromaPaint");
        return client;
    }

    private void Say(string state, bool announce = false, int percent = 0) => tell(new
    {
        type = "update", state, announce, percent,
        current = Current.ToString(3), version = found?.Version.ToString(3),
    });

    /// <summary>Al abrir la app: como mucho una vez al día y sin molestar si no hay conexión.</summary>
    public async Task HelloAsync()
    {
        Say("idle");
        try
        {
            if (Directory.Exists(downloads)) Directory.Delete(downloads, true);
            if (File.Exists(stamp) && DateTime.UtcNow - File.GetLastWriteTimeUtc(stamp) is { TotalHours: < 20 and >= 0 }) return;
        }
        catch (Exception error) when (error is IOException or UnauthorizedAccessException) { }
        await CheckAsync(quiet: true);
    }

    public async Task CheckAsync(bool quiet = false)
    {
        if (busy) return;
        busy = true;
        if (!quiet) Say("checking");
        try
        {
            using var limit = new CancellationTokenSource(TimeSpan.FromSeconds(20));
            using var json = JsonDocument.Parse(await Http.GetStringAsync(Feed, limit.Token));
            found = Read(json.RootElement);
            Mark();
            if (found is not null) Say("available", announce: quiet);
            else if (!quiet) Say("latest");
        }
        catch (Exception error) when (error is HttpRequestException or OperationCanceledException or JsonException or KeyNotFoundException or InvalidOperationException)
        {
            if (!quiet) Say("offline");
        }
        finally { busy = false; }
    }

    /// <summary>La versión publicada si es más nueva y trae un instalador con huella; si no, null.</summary>
    private static Found? Read(JsonElement release)
    {
        if (!Version.TryParse(release.GetProperty("tag_name").GetString()?.TrimStart('v'), out var parsed)) return null;
        var version = Trim(parsed);
        if (version <= Current) return null;
        var name = $"CromaPaint-Windows-{version.ToString(3)}.exe";
        foreach (var asset in release.GetProperty("assets").EnumerateArray())
        {
            if (asset.GetProperty("name").GetString() != name) continue;
            var url = asset.GetProperty("browser_download_url").GetString() ?? "";
            var digest = asset.TryGetProperty("digest", out var d) ? d.GetString() ?? "" : "";
            var size = asset.GetProperty("size").GetInt64();
            // Solo se acepta un archivo de este repositorio, con huella y de un tamaño razonable.
            if (url.StartsWith(Origin, StringComparison.Ordinal) && digest.StartsWith("sha256:", StringComparison.Ordinal) && size is > 0 and < Largest)
                return new Found(version, url, digest[7..], size);
        }
        return null;
    }

    private void Mark()
    {
        try { Directory.CreateDirectory(folder); File.WriteAllText(stamp, ""); }
        catch (Exception error) when (error is IOException or UnauthorizedAccessException) { }
    }

    public async Task InstallAsync()
    {
        if (busy || found is not { } next) return;
        busy = true;
        var file = Path.Combine(downloads, $"CromaPaint-Windows-{next.Version.ToString(3)}.exe");
        try
        {
            Say("downloading");
            Directory.CreateDirectory(downloads);
            await DownloadAsync(next, file);
            Say("installing");
            await Task.Delay(1200);
            Process.Start(new ProcessStartInfo(file, "/SILENT /SUPPRESSMSGBOXES /NORESTART /CLOSEAPPLICATIONS /ABRIR=1") { UseShellExecute = false });
            quit();
        }
        catch (Exception error) when (error is HttpRequestException or OperationCanceledException or IOException or UnauthorizedAccessException or InvalidDataException or System.ComponentModel.Win32Exception)
        {
            try { File.Delete(file); } catch (Exception e) when (e is IOException or UnauthorizedAccessException) { }
            Say("failed");
        }
        finally { busy = false; }
    }

    private async Task DownloadAsync(Found next, string file)
    {
        using var answer = await Http.GetAsync(next.Url, HttpCompletionOption.ResponseHeadersRead);
        answer.EnsureSuccessStatusCode();
        using var hash = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
        await using (var from = await answer.Content.ReadAsStreamAsync())
        await using (var to = File.Create(file))
        {
            var buffer = new byte[1 << 17];
            long done = 0;
            int shown = 0, read;
            while ((read = await from.ReadAsync(buffer)) > 0)
            {
                done += read;
                if (done > next.Size) throw new InvalidDataException("Tamaño inesperado");
                hash.AppendData(buffer, 0, read);
                await to.WriteAsync(buffer.AsMemory(0, read));
                var percent = (int)(done * 100 / next.Size);
                if (percent != shown) Say("downloading", percent: shown = percent);
            }
        }
        if (!Convert.ToHexString(hash.GetHashAndReset()).Equals(next.Hash, StringComparison.OrdinalIgnoreCase))
            throw new InvalidDataException("La huella no coincide");
    }
}
