package com.denezo.esp;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Çalan müzik bilgisi (Spotify, YouTube vb.). Windows'un "medya oturumu" bilgisini PowerShell ile okur;
 * yalnızca Dynamic Island veya Şarkı Sözleri açıkken çalışır, kapanınca süreç sonlandırılır.
 * Yalnızca başlık / sanatçı / süre okunur; hiçbir şey kaydedilmez veya gönderilmez.
 */
public final class MediaInfo {
    public static volatile boolean present;
    public static volatile boolean playing;
    public static volatile String title = "", artist = "", app = "";
    public static volatile double duration;
    public static volatile String error = "";
    public static volatile long trackChanged;

    private static volatile double posBase;
    private static volatile long posStamp;
    private static Process proc;
    private static Thread thread;

    private static final String SCRIPT = String.join("\n",
            "$ErrorActionPreference='Stop'",
            "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8",
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
            "$null=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]",
            "$asTask=([System.WindowsRuntimeSystemExtensions].GetMethods()|Where-Object{$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0]",
            "function Await($op,$type){$m=$asTask.MakeGenericMethod($type);$t=$m.Invoke($null,@($op));$t.Wait(-1)|Out-Null;$t.Result}",
            "$mgrType=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]",
            "$propType=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]",
            "$mgr=Await ($mgrType::RequestAsync()) $mgrType",
            "while($true){",
            "  try{",
            "    $s=$mgr.GetCurrentSession()",
            "    if($s -ne $null){",
            "      $p=Await ($s.TryGetMediaPropertiesAsync()) $propType",
            "      $pb=$s.GetPlaybackInfo()",
            "      $tl=$s.GetTimelineProperties()",
            "      $pos=$tl.Position.TotalSeconds",
            "      if([string]$pb.PlaybackStatus -eq 'Playing'){ $pos+=([DateTimeOffset]::Now-$tl.LastUpdatedTime).TotalSeconds }",
            "      $o=@{ok=1;title=[string]$p.Title;artist=[string]$p.Artist;app=[string]$s.SourceAppUserModelId;status=[string]$pb.PlaybackStatus;pos=[double]$pos;dur=[double]($tl.EndTime.TotalSeconds-$tl.StartTime.TotalSeconds)}",
            "    } else { $o=@{ok=0} }",
            "    [Console]::WriteLine(($o|ConvertTo-Json -Compress))",
            "  } catch { [Console]::WriteLine('{\"ok\":0}') }",
            "  Start-Sleep -Milliseconds 700",
            "}");

    private MediaInfo() {}

    /** Island veya Sözler açıksa okumayı başlatır, ikisi de kapalıysa durdurur. */
    public static synchronized void sync() {
        if (Mod.ISLAND.on || Mod.LYRICS.on) start();
        else stop();
    }

    public static double position() {
        double p = posBase;
        if (playing) p += (System.currentTimeMillis() - posStamp) / 1000.0;
        return duration > 0 ? Math.min(p, duration) : p;
    }

    private static synchronized void start() {
        if (thread != null && thread.isAlive()) return;
        String os = System.getProperty("os.name", "").toLowerCase();
        if (!os.contains("win")) {
            error = "Müzik algılama şimdilik sadece Windows'ta çalışıyor";
            return;
        }
        error = "";
        thread = new Thread(MediaInfo::run, "DenezoEsp-Media");
        thread.setDaemon(true);
        thread.start();
    }

    private static synchronized void stop() {
        if (proc != null) proc.destroy();
        proc = null;
        thread = null;
        present = false;
        playing = false;
    }

    private static void run() {
        try {
            Path dir = SkyImage.dir();
            Files.createDirectories(dir);
            Path script = dir.resolve("media.ps1");
            Files.writeString(script, SCRIPT, StandardCharsets.UTF_8);
            Process p = new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-File", script.toAbsolutePath().toString())
                    .redirectErrorStream(true).start();
            synchronized (MediaInfo.class) { proc = p; }
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) parse(line.trim());
            }
        } catch (Exception e) {
            error = "Müzik okunamadı: " + e.getClass().getSimpleName();
        } finally {
            present = false;
            playing = false;
        }
    }

    private static void parse(String line) {
        if (!line.startsWith("{")) return;
        try {
            JsonObject o = JsonParser.parseString(line).getAsJsonObject();
            if (!o.has("ok") || o.get("ok").getAsInt() == 0) {
                present = false;
                playing = false;
                return;
            }
            String t = str(o, "title"), a = str(o, "artist");
            if (!t.equals(title) || !a.equals(artist)) trackChanged = System.currentTimeMillis();
            title = t;
            artist = a;
            app = str(o, "app");
            playing = "Playing".equalsIgnoreCase(str(o, "status"));
            duration = o.has("dur") ? o.get("dur").getAsDouble() : 0;
            posBase = o.has("pos") ? Math.max(0, o.get("pos").getAsDouble()) : 0;
            posStamp = System.currentTimeMillis();
            present = !t.isEmpty();
        } catch (RuntimeException ignored) {
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
