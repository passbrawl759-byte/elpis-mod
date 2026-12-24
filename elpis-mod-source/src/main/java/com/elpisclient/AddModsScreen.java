package com.elpisclient;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Recherche et installation de mods Modrinth, sans quitter le jeu. */
public class AddModsScreen extends ElpisScreen {
    private static final String API = "https://api.modrinth.com/v2/";
    private static final String GAME = "1.21.11";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build();
    private static boolean restartNeeded;

    private final Screen parent;
    private final TextBox search = new TextBox("Search Modrinth...");
    private final List<JsonObject> results = new ArrayList<>();
    private final Set<String> installed = new HashSet<>();
    private final float[] anim = new float[40];
    private String status = "Loading...";
    private String asked = "";
    private String busy;
    private long typedAt;
    private int request;
    private float scrollY;

    public AddModsScreen(Screen parent) {
        super("Add Mods");
        this.parent = parent;
        CompletableFuture.runAsync(() -> {
            try {
                Set<String> ids = installedIds();
                mc.execute(() -> installed.addAll(ids));
            } catch (Exception ignored) {
            }
        });
        load("");
    }

    @Override
    public void close() {
        mc.setScreen(parent);
    }

    private static byte[] fetch(String url, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                .header("User-Agent", "ElpisClient (discord.gg/64TJqes42s)");
        if (body != null) b.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<byte[]> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() != 200) throw new IllegalStateException("Modrinth error " + r.statusCode());
        return r.body();
    }

    private static JsonElement json(String url, String body) throws Exception {
        return JsonParser.parseString(new String(fetch(url, body), StandardCharsets.UTF_8));
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String hash(String algorithm, byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(data));
    }

    private Path modsDir() {
        return mc.runDirectory.toPath().resolve("mods");
    }

    /** Reconnait les mods deja presents par leur empreinte, pour ne jamais installer un doublon. */
    private Set<String> installedIds() throws Exception {
        JsonArray hashes = new JsonArray();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(modsDir(), "*.{jar,disabled}")) {
            for (Path f : files) hashes.add(hash("SHA-1", Files.readAllBytes(f)));
        }
        JsonObject body = new JsonObject();
        body.add("hashes", hashes);
        body.addProperty("algorithm", "sha1");
        Set<String> ids = new HashSet<>();
        ids.add("P7dR8mSH"); // Fabric API, toujours la avec Elpis
        for (Map.Entry<String, JsonElement> e : json(API + "version_files", body.toString()).getAsJsonObject().entrySet()) {
            ids.add(e.getValue().getAsJsonObject().get("project_id").getAsString());
        }
        return ids;
    }

    private void load(String query) {
        int mine = ++request;
        asked = query;
        status = "Searching...";
        String facets = "[[\"project_type:mod\"],[\"categories:fabric\"],[\"versions:" + GAME
                + "\"],[\"client_side:required\",\"client_side:optional\"]]";
        String url = API + "search?limit=40&index=" + (query.isEmpty() ? "downloads" : "relevance")
                + "&query=" + enc(query) + "&facets=" + enc(facets);
        CompletableFuture.runAsync(() -> {
            try {
                JsonArray hits = json(url, null).getAsJsonObject().getAsJsonArray("hits");
                mc.execute(() -> {
                    if (mine != request) return;
                    results.clear();
                    hits.forEach(h -> results.add(h.getAsJsonObject()));
                    scrollY = 0;
                    status = results.isEmpty() ? "No mod found." : "";
                });
            } catch (Exception e) {
                mc.execute(() -> {
                    if (mine == request) status = "Modrinth unreachable. Press Enter to retry.";
                });
            }
        });
    }

    /** Liste le mod et ses dependances obligatoires avant de telecharger quoi que ce soit. */
    private void plan(String project, Set<String> have, Map<String, JsonObject> files) throws Exception {
        if (have.contains(project) || files.containsKey(project)) return;
        JsonArray versions = json(API + "project/" + project + "/version?loaders=" + enc("[\"fabric\"]")
                + "&game_versions=" + enc("[\"" + GAME + "\"]"), null).getAsJsonArray();
        if (versions.isEmpty()) throw new IllegalStateException("A required mod has no " + GAME + " version");
        JsonObject best = versions.get(0).getAsJsonObject();
        for (JsonElement v : versions) {
            if (v.getAsJsonObject().get("version_type").getAsString().equals("release")) {
                best = v.getAsJsonObject();
                break;
            }
        }
        JsonObject file = best.getAsJsonArray("files").get(0).getAsJsonObject();
        for (JsonElement f : best.getAsJsonArray("files")) {
            if (f.getAsJsonObject().get("primary").getAsBoolean()) file = f.getAsJsonObject();
        }
        files.put(project, file);
        for (JsonElement d : best.getAsJsonArray("dependencies")) {
            JsonObject dep = d.getAsJsonObject();
            if (dep.get("project_id").isJsonNull()) continue;
            String id = dep.get("project_id").getAsString();
            String type = dep.get("dependency_type").getAsString();
            if (type.equals("required")) plan(id, have, files);
            if (type.equals("incompatible") && have.contains(id)) {
                throw new IllegalStateException("Incompatible with one of your mods");
            }
        }
    }

    private void install(String project, String slug, String title) {
        if (FabricLoader.getInstance().isModLoaded("vulkanmod") && (slug.equals("sodium") || slug.equals("iris"))) {
            status = title + " does not work with Vulkan.";
            return;
        }
        busy = project;
        status = "Installing " + title + "...";
        CompletableFuture.runAsync(() -> {
            try {
                Set<String> have = installedIds();
                Map<String, JsonObject> files = new LinkedHashMap<>();
                plan(project, have, files);
                Map<Path, Path> moves = new LinkedHashMap<>();
                for (JsonObject f : files.values()) {
                    String url = f.get("url").getAsString();
                    String name = Path.of(f.get("filename").getAsString()).getFileName().toString();
                    if (!url.startsWith("https://cdn.modrinth.com/") || !name.endsWith(".jar")) {
                        throw new IllegalStateException("Unsafe file refused");
                    }
                    byte[] data = fetch(url, null);
                    if (!hash("SHA-512", data).equals(f.getAsJsonObject("hashes").get("sha512").getAsString())) {
                        throw new IllegalStateException("Corrupted download, try again");
                    }
                    Path part = modsDir().resolve(name + ".part");
                    Files.write(part, data);
                    moves.put(part, modsDir().resolve(name));
                }
                for (Map.Entry<Path, Path> m : moves.entrySet()) {
                    Files.move(m.getKey(), m.getValue(), StandardCopyOption.REPLACE_EXISTING);
                }
                mc.execute(() -> {
                    installed.addAll(files.keySet());
                    installed.add(project);
                    restartNeeded = true;
                    busy = null;
                    status = title + " installed.";
                });
            } catch (Exception e) {
                mc.execute(() -> {
                    busy = null;
                    status = e instanceof IllegalStateException ? e.getMessage() : "Install failed, try again.";
                });
            }
        });
    }

    @Override
    protected void frame(DrawContext ctx) {
        background(ctx, dt);
        int pw = Math.min(520, width - 16), ph = Math.min(320, height - 16);
        int px = (width - pw) / 2, py = (height - ph) / 2;
        Ui.rrect(ctx, px, py, pw, ph, 8, Ui.PANEL);
        Ui.rborder(ctx, px, py, pw, ph, 8, 0x40FFFFFF);
        if (button(ctx, "Back", px + 10, py + 10, 40, 16, false)) pending = this::close;
        Ui.textShadow(ctx, "Add Mods", px + 58, py + 14, Ui.TEXT);

        int sw = Math.min(200, pw - 130);
        int sx = px + pw - sw - 10;
        if (pressed) search.focused = hov(sx, py + 10, sw, 16);
        String before = search.text;
        boolean enter = search.update();
        if (!before.equals(search.text)) typedAt = System.currentTimeMillis();
        String q = search.text.trim();
        if (enter || (!q.equals(asked) && System.currentTimeMillis() - typedAt > 450)) load(q);
        search.draw(ctx, sx, py + 10, sw, 16);

        int gy = py + 34, gh = ph - 56, cardH = 36;
        int cardW = (pw - 26) / 2;
        int max = Math.max(0, (results.size() + 1) / 2 * (cardH + 6) - gh);
        scrollY = Math.max(0, Math.min(max, scrollY - (float) scroll * 28f));
        ctx.enableScissor(px + 10, gy, px + pw - 10, gy + gh);
        for (int i = 0; i < results.size(); i++) {
            int x = px + 10 + (i % 2) * (cardW + 6);
            int y = gy + (i / 2) * (cardH + 6) - Math.round(scrollY);
            if (y + cardH < gy || y > gy + gh) continue;
            JsonObject m = results.get(i);
            String id = m.get("project_id").getAsString();
            String title = m.get("title").getAsString();
            boolean hover = hov(x, y, cardW, cardH) && hov(px, gy, pw, gh);
            anim[i] += ((hover ? 1f : 0f) - anim[i]) * Math.min(1f, dt * 12f);
            Ui.rrect(ctx, x, y, cardW, cardH, 5, Ui.mix(Ui.CARD, Ui.CARD_HOVER, anim[i]));
            Ui.rborder(ctx, x, y, cardW, cardH, 5, Ui.mix(Ui.BORDER, Ui.ACCENT, anim[i]));
            Ui.rrect(ctx, x + 5, y + 5, 26, 26, 5, Ui.ACCENT_DARK);
            Ui.ctext(ctx, title.substring(0, 1).toUpperCase(), x + 18, y + 14, Ui.TEXT);
            int bx = x + cardW - 49;
            int tw = bx - x - 41;
            Ui.text(ctx, Ui.fit(title, tw), x + 36, y + 8, Ui.TEXT);
            Ui.text(ctx, Ui.fit(m.get("description").getAsString(), tw), x + 36, y + 21, Ui.DIM);
            if (installed.contains(id)) {
                Ui.ctext(ctx, "Added", bx + 22, y + 14, Ui.ACCENT_LIGHT);
            } else {
                boolean click = button(ctx, id.equals(busy) ? "..." : "Add", bx, y + 10, 44, 16, true);
                if (click && hover && busy == null) install(id, m.get("slug").getAsString(), title);
            }
            if (hover) tooltip = null;
        }
        ctx.disableScissor();

        String foot = !status.isEmpty() ? status
                : restartNeeded ? "Restart Minecraft to load your new mods." : "Mods from Modrinth for " + GAME;
        Ui.text(ctx, Ui.fit(foot, pw - 20), px + 10, py + ph - 15, restartNeeded ? Ui.ACCENT_LIGHT : Ui.DIM);
    }
}
