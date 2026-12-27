package com.elpisclient;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.Identifier;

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
    private String status = "Loading...";
    private String asked = "";
    private String busy;
    private long typedAt;
    private int request;
    private float scrollY;
    private float scrollTarget;
    private float shownAt;
    private boolean loading;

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
        Icons.clear();
        mc.setScreen(parent);
    }

    static byte[] fetch(String url, String body) throws Exception {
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
        loading = true;
        String facets = "[[\"project_type:mod\"],[\"categories:fabric\"],[\"versions:" + GAME
                + "\"],[\"client_side:required\",\"client_side:optional\"]]";
        String url = API + "search?limit=40&index=" + (query.isEmpty() ? "downloads" : "relevance")
                + "&query=" + enc(query) + "&facets=" + enc(facets);
        CompletableFuture.runAsync(() -> {
            try {
                JsonArray hits = json(url, null).getAsJsonObject().getAsJsonArray("hits");
                mc.execute(() -> {
                    if (mine != request) return;
                    loading = false;
                    results.clear();
                    hits.forEach(h -> results.add(h.getAsJsonObject()));
                    scrollY = scrollTarget = 0;
                    shownAt = age;
                    status = results.isEmpty() ? "No mod found." : "";
                });
            } catch (Exception e) {
                mc.execute(() -> {
                    if (mine != request) return;
                    loading = false;
                    status = "Modrinth unreachable. Press Enter to retry.";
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

    private static String count(long n) {
        if (n >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", n / 1e6);
        if (n >= 1_000) return n / 1_000 + "K";
        return String.valueOf(n);
    }

    @Override
    protected void frame(DrawContext ctx) {
        float open = appear(0f, 0.24f);
        int pw = Math.min(600, width - 16), ph = Math.min(340, height - 16);
        int px = (width - pw) / 2, py = (height - ph) / 2;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0, (1 - open) * 14);
        Ui.fade = open;
        Ui.glow(ctx, px, py, pw, ph, 18, 0x70000000);
        Ui.rrect(ctx, px, py, pw, ph, 9, Ui.PANEL);
        Ui.rborder(ctx, px, py, pw, ph, 9, 0x38FFFFFF);
        if (button(ctx, "Back", px + 10, py + 10, 40, 18, false)) pending = this::close;
        Ui.textShadow(ctx, "Add Mods", px + 60, py + 10, Ui.TEXT);
        Ui.text(ctx, "From Modrinth, for " + GAME, px + 60, py + 21, Ui.DIM);

        int sw = Math.min(200, pw - 180);
        int sx = px + pw - sw - 10;
        if (pressed) search.focused = hov(sx, py + 10, sw, 18);
        String before = search.text;
        boolean enter = search.update();
        if (!before.equals(search.text)) typedAt = System.currentTimeMillis();
        String q = search.text.trim();
        if (enter || (!q.equals(asked) && System.currentTimeMillis() - typedAt > 450)) load(q);
        search.draw(ctx, sx, py + 10, sw, 18);

        int gy = py + 38, gh = ph - 62, cardH = 44, gap = 6;
        int cols = pw >= 380 ? 2 : 1;
        int cardW = (pw - 28 - gap * (cols - 1)) / cols;
        int contentH = (results.size() + cols - 1) / cols * (cardH + gap) - gap;
        int max = Math.max(0, contentH - gh);
        scrollTarget = Math.max(0, Math.min(max, scrollTarget - (float) scroll * 34f));
        scrollY = to(scrollY, scrollTarget, 16f);
        boolean inArea = hov(px, gy, pw, gh);
        ctx.enableScissor(px + 4, gy - 1, px + pw - 4, gy + gh);
        if (loading && results.isEmpty()) {
            // Cartes vides qui respirent pendant la recherche
            float pulse = 0.55f + 0.25f * (float) Math.sin(age * 4);
            for (int i = 0; i < cols * (gh / (cardH + gap) + 1); i++) {
                int x = px + 10 + i % cols * (cardW + gap), y = gy + i / cols * (cardH + gap);
                Ui.fade = open * pulse;
                Ui.rrect(ctx, x, y, cardW, cardH, 6, Ui.CARD);
                Ui.rrect(ctx, x + 7, y + 7, 30, 30, 6, 0x18FFFFFF);
                Ui.rrect(ctx, x + 44, y + 11, cardW / 3, 7, 3, 0x18FFFFFF);
                Ui.rrect(ctx, x + 44, y + 25, cardW / 2, 6, 3, 0x10FFFFFF);
            }
        }
        for (int i = 0; i < results.size(); i++) {
            int y = gy + i / cols * (cardH + gap) - Math.round(scrollY);
            if (y + cardH < gy || y > gy + gh) continue;
            float in = appear(shownAt + Math.min(i, 12) * 0.02f, 0.22f);
            Ui.fade = open * in * (loading ? 0.5f : 1f);
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(0, (1 - in) * 8);
            card(ctx, results.get(i), px + 10 + i % cols * (cardW + gap), y, cardW, cardH, inArea);
            ctx.getMatrices().popMatrix();
        }
        ctx.disableScissor();
        Ui.fade = open;
        scrollbar(ctx, px + pw - 8, gy, gh, contentH, max, scrollY);

        String foot = !status.isEmpty() ? status
                : restartNeeded ? "Restart Minecraft to load your new mods." : results.size() + " mods";
        Ui.text(ctx, Ui.fit(foot, pw - 20), px + 10, py + ph - 16, restartNeeded ? Ui.ACCENT_LIGHT : Ui.DIM);
        ctx.getMatrices().popMatrix();
    }

    private void card(DrawContext ctx, JsonObject m, int x, int y, int w, int h, boolean inArea) {
        String id = m.get("project_id").getAsString();
        String title = m.get("title").getAsString();
        boolean hover = inArea && hov(x, y, w, h);
        float hot = hover(id, hover);
        if (hot > 0) Ui.glow(ctx, x, y, w, h, 8, Ui.alpha(Ui.ACCENT, (int) (0x40 * hot)));
        Ui.rrect(ctx, x, y, w, h, 6, Ui.mix(Ui.CARD, Ui.CARD_HOVER, hot));
        Ui.rborder(ctx, x, y, w, h, 6, Ui.mix(Ui.BORDER, Ui.alpha(Ui.ACCENT_LIGHT, 0xC0), hot));

        JsonElement url = m.get("icon_url");
        Identifier icon = url == null || url.isJsonNull() ? null : Icons.get(url.getAsString());
        if (icon != null) {
            float shown = hover("icon:" + id, true);
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, icon, x + 7, y + 7, 0f, 0f, 30, 30,
                    Icons.SIZE, Icons.SIZE, Icons.SIZE, Icons.SIZE, Ui.alpha(0xFFFFFFFF, (int) (255 * shown * Ui.fade)));
        } else {
            Ui.rrect(ctx, x + 7, y + 7, 30, 30, 6, Ui.ACCENT_DARK);
            Ui.ctext(ctx, title.isEmpty() ? "?" : title.substring(0, 1).toUpperCase(), x + 22, y + 18, Ui.TEXT);
        }

        int bx = x + w - 50;
        int tw = bx - x - 50;
        Ui.text(ctx, Ui.fit(title, tw), x + 44, y + 7, Ui.TEXT);
        Ui.text(ctx, Ui.fit(m.get("description").getAsString(), tw), x + 44, y + 19, Ui.DIM);
        String author = m.has("author") ? "  -  " + m.get("author").getAsString() : "";
        String line = count(m.get("downloads").getAsLong()) + " downloads";
        if (Ui.tw(line + author) <= tw) line += author;
        Ui.text(ctx, Ui.fit(line, tw), x + 44, y + 31, Ui.FAINT);
        if (installed.contains(id)) {
            Ui.rrect(ctx, bx, y + 14, 43, 16, 5, Ui.alpha(Ui.ACCENT, 0x30));
            Ui.ctext(ctx, "Added", bx + 21, y + 18, Ui.ACCENT_LIGHT);
        } else {
            boolean click = button(ctx, id.equals(busy) ? "..." : "Add", bx, y + 14, 43, 16, true);
            if (click && inArea && busy == null) install(id, m.get("slug").getAsString(), title);
        }
    }
}
