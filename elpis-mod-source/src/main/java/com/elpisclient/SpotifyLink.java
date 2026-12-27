package com.elpisclient;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Parle avec l'application Spotify de ce PC, par le lecteur multimedia de Windows (voir spotify.ps1).
 * Aucun compte a relier. Rien ne tourne tant que Spotify est ferme ou que le widget est eteint.
 */
final class SpotifyLink {
    /** Ce que Spotify joue. pos est vrai a l'instant at. volume = -1 : inconnu. */
    record Track(String title, String artist, boolean playing, long pos, long length, int volume, long at) {
        long now() {
            long p = playing ? pos + System.currentTimeMillis() - at : pos;
            return Math.max(0, Math.min(length, p));
        }
    }

    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    private static final long HOLD = 900;

    private static final ExecutorService SENDER = Executors.newSingleThreadExecutor(r -> daemon(r, "elpis-spotify-send"));

    /** null : Spotify est ferme ou ne joue rien. */
    static volatile Track track;
    /** Vrai si le lien avec Windows a echoue plusieurs fois de suite. */
    static volatile boolean broken;
    /** Fil du jeu seulement. */
    static Identifier cover;

    private static volatile long wanted;
    private static volatile Process process;
    // Apres un clic, on garde notre valeur le temps que Spotify reponde
    private static volatile long holdPlaying;
    private static volatile long holdPosition;
    private static volatile long holdVolume;
    private static boolean started;
    private static int coverId;

    private SpotifyLink() {}

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    /** Appele a chaque tick tant que le widget est allume. */
    static void want() {
        wanted = System.currentTimeMillis();
        if (started || !WINDOWS) return;
        started = true;
        daemon(SpotifyLink::watch, "elpis-spotify").start();
    }

    /** Demarre et arrete le petit programme selon les besoins. */
    private static void watch() {
        int failures = 0;
        long retryAt = 0;
        long startedAt = 0;
        while (true) {
            try {
                Thread.sleep(2000);
                long now = System.currentTimeMillis();
                boolean useful = now - wanted < 60_000 && spotifyOpen();
                Process p = process;
                if (p != null && !p.isAlive()) {
                    process = null;
                    track = null;
                    failures = now - startedAt < 20_000 ? failures + 1 : 0;
                    retryAt = now + 5000L * failures;
                    broken = failures >= 4;
                } else if (p != null && !useful) {
                    p.getOutputStream().close(); // il s'arrete tout seul a la fin de son entree
                    if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) p.destroy();
                    process = null;
                    track = null;
                } else if (p == null && useful && !broken && now >= retryAt) {
                    startedAt = now;
                    process = start();
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                e.printStackTrace();
                broken = true;
            }
        }
    }

    private static boolean spotifyOpen() {
        return ProcessHandle.allProcesses()
                .anyMatch(p -> p.info().command().map(c -> c.toLowerCase(Locale.ROOT).endsWith("spotify.exe")).orElse(false));
    }

    private static Process start() throws IOException {
        Path script = ElpisConfig.dir().resolve("spotify.ps1");
        try (InputStream in = SpotifyLink.class.getResourceAsStream("/assets/elpis/music/spotify.ps1")) {
            Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
        }
        String windows = System.getenv().getOrDefault("SystemRoot", "C:\\Windows");
        File log = ElpisConfig.dir().resolve("spotify.log").toFile();
        Process p = new ProcessBuilder(windows + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe",
                "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.toAbsolutePath().toString())
                .redirectError(ProcessBuilder.Redirect.to(log)).start();
        daemon(() -> listen(p), "elpis-spotify-read").start();
        return p;
    }

    private static void listen(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                if (!line.startsWith("{")) continue;
                try {
                    read(JsonParser.parseString(line).getAsJsonObject());
                } catch (RuntimeException e) {
                    e.printStackTrace(); // une ligne abimee : la suivante arrive dans une demi-seconde
                }
            }
        } catch (IOException e) {
            // le programme s'est arrete
        }
    }

    static void read(JsonObject o) {
        if (o.has("cover")) {
            showCover(o.get("cover").getAsString());
            return;
        }
        if (!o.get("on").getAsBoolean()) {
            track = null;
            return;
        }
        long now = System.currentTimeMillis();
        Track old = track;
        boolean playing = o.get("playing").getAsBoolean();
        long pos = o.get("pos").getAsLong();
        int volume = o.get("vol").getAsInt();
        if (old != null) {
            if (now < holdPlaying) playing = old.playing;
            if (now < holdPosition) pos = old.now();
            if (now < holdVolume) volume = old.volume;
        }
        track = new Track(o.get("title").getAsString(), o.get("artist").getAsString(), playing, pos, o.get("dur").getAsLong(), volume, now);
    }

    // ---------- Commandes ----------

    static void toggle() {
        Track t = track;
        if (t == null) return;
        long now = System.currentTimeMillis();
        holdPlaying = now + HOLD;
        track = new Track(t.title, t.artist, !t.playing, t.now(), t.length, t.volume, now);
        send("toggle");
    }

    static void next() {
        if (track != null) send("next");
    }

    static void previous() {
        if (track != null) send("prev");
    }

    static void seek(long ms) {
        Track t = track;
        if (t == null) return;
        long now = System.currentTimeMillis();
        holdPosition = now + HOLD;
        track = new Track(t.title, t.artist, t.playing, ms, t.length, t.volume, now);
        send("seek " + ms);
    }

    static void volume(int percent) {
        Track t = track;
        if (t == null || t.volume < 0) return;
        int v = Math.max(0, Math.min(100, percent));
        long now = System.currentTimeMillis();
        holdVolume = now + HOLD;
        track = new Track(t.title, t.artist, t.playing, t.now(), t.length, v, now);
        send("vol " + v);
    }

    private static void send(String line) {
        Process p = process;
        if (p == null) return;
        SENDER.execute(() -> {
            try {
                OutputStream out = p.getOutputStream();
                out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
            } catch (IOException e) {
                // le programme vient de s'arreter
            }
        });
    }

    /** Ouvre l'application Spotify. */
    static void open() {
        if (!WINDOWS) return;
        try {
            new ProcessBuilder("explorer.exe", "spotify:").start();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // ---------- Pochette ----------

    private static void showCover(String base64) {
        int[] pixels = null;
        try {
            if (!base64.isEmpty()) pixels = Icons.square(crop(Icons.read(Base64.getDecoder().decode(base64))));
        } catch (Exception | LinkageError e) {
            e.printStackTrace(); // image illisible : l'icone de son la remplace
        }
        int[] argb = pixels;
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> {
            if (cover != null) mc.getTextureManager().destroyTexture(cover);
            cover = null;
            if (argb == null) return;
            NativeImage img = new NativeImage(Icons.SIZE, Icons.SIZE, false);
            for (int i = 0; i < argb.length; i++) img.setColorArgb(i % Icons.SIZE, i / Icons.SIZE, argb[i]);
            cover = Identifier.of("elpis", "music/cover" + coverId++);
            mc.getTextureManager().registerTexture(cover, new Look.Smooth(img));
        });
    }

    /** Spotify donne a Windows une image de 300x300 avec la pochette au centre d'un cadre uni : on enleve le cadre. */
    static BufferedImage crop(BufferedImage img) {
        if (img.getWidth() != 300 || img.getHeight() != 300) return img;
        int edge = img.getRGB(2, 150);
        for (int y = 10; y < 230; y += 10) {
            if (img.getRGB(2, y) != edge || img.getRGB(30, y) != edge || img.getRGB(297, y) != edge) return img;
        }
        return img.getSubimage(34, 1, 233, 233);
    }
}
