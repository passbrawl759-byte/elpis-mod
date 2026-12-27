package com.elpisclient;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.resource.InputSupplier;
import net.minecraft.resource.ResourcePack;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.http.HttpResponse;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Resource packs : recherche et installation depuis Modrinth, activation et ordre, sans quitter le jeu. */
public class PacksScreen extends ElpisScreen {
    private static final String[][] FILTERS = {
        {"All", ""}, {"32x", "32x"}, {"64x", "64x"}, {"128x", "128x"}, {"Realistic", "realistic"},
        {"Vanilla", "vanilla-like"}, {"Simple", "simplistic"}, {"Themed", "themed"}, {"PvP", "combat"}
    };
    private static final int PAGE = 40;
    /** Empreintes deja calculees : un gros pack n'est relu que s'il change. */
    private static final Map<String, String> HASHES = new ConcurrentHashMap<>();

    private final Screen parent;
    private final ResourcePackManager manager = mc.getResourcePackManager();
    private final TextBox search = new TextBox("Search packs...");
    final List<JsonObject> results = new ArrayList<>();
    /** Projet Modrinth -> pack installe. */
    final Map<String, String> installed = new HashMap<>();
    /** Packs choisis, du moins prioritaire au plus prioritaire. Appliques seulement par apply(). */
    List<String> enabled = new ArrayList<>();
    String status = "";
    volatile String busy;
    private volatile int percent;
    private boolean mine;
    private boolean reloading;
    private boolean loading;
    private int filter;
    private int total;
    private int request;
    private String asked = "";
    private long typedAt;
    private float shownAt;
    private float scrollY;
    private float scrollTarget;

    public PacksScreen(Screen parent) {
        super("Resource Packs");
        this.parent = parent;
        manager.scanPacks();
        sync();
        CompletableFuture.runAsync(() -> {
            try {
                Map<String, String> found = installedProjects(mc.getResourcePackDir());
                mc.execute(() -> found.forEach(installed::putIfAbsent));
            } catch (Exception e) {
                // Hors ligne : les packs installes restent dans "My packs"
            }
        });
        load("", 0);
    }

    // ---------- Packs du joueur ----------

    private void sync() {
        enabled = new ArrayList<>(manager.getEnabledIds());
    }

    boolean dirty() {
        return !enabled.equals(new ArrayList<>(manager.getEnabledIds()));
    }

    /** Les packs que le joueur peut vraiment activer ou couper (pas ceux du jeu et des mods). */
    private static boolean free(ResourcePackProfile p) {
        return p != null && !p.isRequired() && !p.isPinned();
    }

    void toggle(String id) {
        if (enabled.remove(id)) return;
        ResourcePackProfile pack = manager.getProfile(id);
        if (pack == null) return;
        List<ResourcePackProfile> list = new ArrayList<>();
        for (String e : enabled) if (manager.getProfile(e) != null) list.add(manager.getProfile(e));
        pack.getInitialPosition().insert(list, pack, ResourcePackProfile::getPosition, false);
        enabled = new ArrayList<>(list.stream().map(ResourcePackProfile::getId).toList());
    }

    /** Echange un pack avec son voisin : +1 le rend plus prioritaire, -1 moins. */
    void move(String id, int way) {
        int from = enabled.indexOf(id);
        for (int i = from + way; from >= 0 && i >= 0 && i < enabled.size(); i += way) {
            if (free(manager.getProfile(enabled.get(i)))) {
                Collections.swap(enabled, from, i);
                return;
            }
        }
    }

    void apply() {
        if (!dirty()) return;
        manager.setEnabledProfiles(enabled);
        mc.options.refreshResourcePacks(manager);
        sync();
        status = "";
    }

    /** Actifs d'abord, le plus prioritaire en haut, puis les autres par ordre alphabetique. */
    private List<ResourcePackProfile> myPacks() {
        List<ResourcePackProfile> on = new ArrayList<>();
        for (String id : enabled) if (free(manager.getProfile(id))) on.add(0, manager.getProfile(id));
        List<ResourcePackProfile> off = new ArrayList<>(manager.getProfiles().stream()
                .filter(p -> free(p) && !enabled.contains(p.getId()))
                .sorted(Comparator.comparing(PacksScreen::name, String.CASE_INSENSITIVE_ORDER)).toList());
        on.addAll(off);
        String q = search.text.trim().toLowerCase(Locale.ROOT);
        on.removeIf(p -> !name(p).toLowerCase(Locale.ROOT).contains(q));
        return on;
    }

    private static String plain(String s) {
        return Objects.requireNonNullElse(Formatting.strip(s), "").replace('\n', ' ').trim();
    }

    private static String name(ResourcePackProfile p) {
        String s = plain(p.getDisplayName().getString());
        return s.toLowerCase(Locale.ROOT).endsWith(".zip") ? s.substring(0, s.length() - 4) : s;
    }

    private static byte[] picture(ResourcePackProfile p) throws Exception {
        try (ResourcePack pack = p.createResourcePack()) {
            InputSupplier<InputStream> in = pack.openRoot("pack.png");
            if (in == null) throw new IllegalStateException("no icon");
            try (InputStream s = in.get()) {
                return s.readAllBytes();
            }
        }
    }

    // ---------- Modrinth ----------

    private static String hash(String algorithm, Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance(algorithm);
        byte[] buf = new byte[1 << 16];
        try (InputStream in = Files.newInputStream(file)) {
            for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    /** Reconnait les packs deja presents par leur empreinte. */
    private static Map<String, String> installedProjects(Path dir) throws Exception {
        Map<String, String> packs = new HashMap<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, f -> f.toString().toLowerCase(Locale.ROOT).endsWith(".zip") && Files.isRegularFile(f))) {
            for (Path f : files) {
                String key = f + "|" + Files.size(f) + "|" + Files.getLastModifiedTime(f);
                String sha = HASHES.get(key);
                if (sha == null) HASHES.put(key, sha = hash("SHA-1", f));
                packs.put(sha, "file/" + f.getFileName());
            }
        }
        Map<String, String> out = new HashMap<>();
        if (packs.isEmpty()) return out;
        JsonArray hashes = new JsonArray();
        packs.keySet().forEach(hashes::add);
        JsonObject body = new JsonObject();
        body.add("hashes", hashes);
        body.addProperty("algorithm", "sha1");
        for (Map.Entry<String, JsonElement> e : AddModsScreen.json(AddModsScreen.API + "version_files", body.toString()).getAsJsonObject().entrySet()) {
            out.put(e.getValue().getAsJsonObject().get("project_id").getAsString(), packs.get(e.getKey()));
        }
        return out;
    }

    /** from = 0 : nouvelle recherche. Sinon la suite de la liste. */
    private void load(String query, int from) {
        int me = ++request;
        asked = query;
        loading = true;
        if (from == 0) status = "Searching...";
        String cat = FILTERS[filter][1];
        String facets = "[[\"project_type:resourcepack\"],[\"versions:" + AddModsScreen.GAME + "\"]"
                + (cat.isEmpty() ? "" : ",[\"categories:" + cat + "\"]") + "]";
        String url = AddModsScreen.API + "search?limit=" + PAGE + "&offset=" + from + "&index=" + (query.isEmpty() ? "downloads" : "relevance")
                + "&query=" + AddModsScreen.enc(query) + "&facets=" + AddModsScreen.enc(facets);
        CompletableFuture.runAsync(() -> {
            try {
                JsonObject page = AddModsScreen.json(url, null).getAsJsonObject();
                mc.execute(() -> {
                    if (me != request) return;
                    loading = false;
                    total = page.get("total_hits").getAsInt();
                    if (from == 0) {
                        results.clear();
                        shownAt = age;
                        if (!mine) scrollY = scrollTarget = 0;
                    }
                    int before = results.size();
                    page.getAsJsonArray("hits").forEach(h -> results.add(h.getAsJsonObject()));
                    if (results.size() == before) total = before;
                    if (from == 0) status = results.isEmpty() ? "No pack found." : "";
                });
            } catch (Exception e) {
                mc.execute(() -> {
                    if (me != request) return;
                    loading = false;
                    if (from > 0) total = results.size(); // pas de nouvel essai en boucle
                    status = "Modrinth unreachable. Press Enter to retry.";
                });
            }
        });
    }

    /** Telecharge vers un fichier provisoire et refuse tout ce qui ne correspond pas a l'empreinte annoncee. */
    static void download(String url, Path part, String sha512, long size, java.util.function.IntConsumer progress) throws Exception {
        HttpResponse<InputStream> r = AddModsScreen.HTTP.send(AddModsScreen.request(url).build(), HttpResponse.BodyHandlers.ofInputStream());
        MessageDigest md = MessageDigest.getInstance("SHA-512");
        long done = 0;
        try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part)) {
            if (r.statusCode() != 200) throw new IllegalStateException("Modrinth error " + r.statusCode());
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) > 0; ) {
                done += n;
                if (done > size) break;
                md.update(buf, 0, n);
                out.write(buf, 0, n);
                progress.accept((int) (100 * done / size));
            }
        }
        if (done != size || !HexFormat.of().formatHex(md.digest()).equals(sha512)) {
            throw new IllegalStateException("Corrupted download, try again");
        }
    }

    void install(String project, String title) {
        busy = project;
        percent = 0;
        status = "Installing " + title + "...";
        Path dir = mc.getResourcePackDir();
        CompletableFuture.runAsync(() -> {
            Path part = null;
            try {
                JsonObject version = AddModsScreen.version(project, "minecraft");
                JsonObject file = AddModsScreen.primary(version);
                String url = file.get("url").getAsString();
                String name = Path.of(file.get("filename").getAsString()).getFileName().toString();
                String sha = file.getAsJsonObject("hashes").get("sha512").getAsString();
                if (!url.startsWith("https://cdn.modrinth.com/") || !name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    throw new IllegalStateException("Unsafe file refused");
                }
                Path target = dir.resolve(name);
                boolean had = Files.exists(target);
                if (had && (!Files.isRegularFile(target) || !hash("SHA-512", target).equals(sha))) {
                    throw new IllegalStateException("You already have another pack named " + name);
                }
                if (!had) {
                    part = dir.resolve(name + ".part");
                    download(url, part, sha, file.get("size").getAsLong(), p -> percent = p);
                    Files.move(part, target);
                }
                boolean needsMods = false;
                for (JsonElement d : version.getAsJsonArray("dependencies")) {
                    needsMods |= d.getAsJsonObject().get("dependency_type").getAsString().equals("required");
                }
                String more = needsMods ? " It also needs a mod or pack: see its Modrinth page." : "";
                mc.execute(() -> installed(project, title, "file/" + name, more));
            } catch (Exception e) {
                mc.execute(() -> {
                    busy = null;
                    status = e instanceof IllegalStateException ? e.getMessage() : "Install failed, try again.";
                });
            } finally {
                try {
                    if (part != null) Files.deleteIfExists(part);
                } catch (Exception e) {
                    // Le fichier provisoire sera remplace au prochain essai
                }
            }
        });
    }

    /** Le pack vient d'arriver : il est choisi tout de suite, et charge avec "Apply". */
    private void installed(String project, String title, String id, String more) {
        busy = null;
        if (mc.currentScreen != this) return;
        manager.scanPacks();
        if (manager.getProfile(id) == null) {
            status = title + " cannot be read by Minecraft.";
            return;
        }
        installed.put(project, id);
        if (!enabled.contains(id)) toggle(id);
        status = title + " installed." + (dirty() ? " Press Apply to see it." : "") + more;
    }

    // ---------- Ecran ----------

    @Override
    public void close() {
        apply();
        Icons.clear();
        mc.setScreen(parent);
    }

    void tab(boolean my) {
        if (mine == my) return;
        mine = my;
        scrollY = scrollTarget = 0;
        shownAt = age;
        if (my) manager.scanPacks(); // un pack a pu etre ajoute dans le dossier
    }

    @Override
    protected void frame(DrawContext ctx) {
        // Pendant le rechargement du jeu, les clics ne comptent pas
        boolean wait = mc.getOverlay() != null;
        if (wait) pressed = false;
        if (reloading && !wait) sync(); // le jeu coupe lui-meme un pack casse
        reloading = wait;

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
        Ui.textShadow(ctx, "Resource Packs", px + 60, py + 10, Ui.TEXT);
        Ui.text(ctx, "From Modrinth, for " + AddModsScreen.GAME, px + 60, py + 21, Ui.DIM);

        int sw = Math.min(200, pw - 190), sx = px + pw - sw - 10;
        if (pressed) search.focused = hov(sx, py + 10, sw, 18);
        String before = search.text;
        boolean enter = search.update();
        if (!before.equals(search.text)) typedAt = System.currentTimeMillis();
        String q = search.text.trim();
        if (!mine && (enter || (!q.equals(asked) && System.currentTimeMillis() - typedAt > 450))) load(q, 0);
        search.draw(ctx, sx, py + 10, sw, 18);
        tabs(ctx, px + 10, py + 35, px + pw - 10);

        int gy = py + 56, gh = ph - 82;
        boolean inArea = hov(px, gy, pw, gh);
        List<ResourcePackProfile> packs = mine ? myPacks() : List.of();
        int cardH = mine ? 34 : 44, gap = mine ? 5 : 6;
        int cols = !mine && pw >= 380 ? 2 : 1;
        int cardW = (pw - 28 - gap * (cols - 1)) / cols;
        int count = mine ? packs.size() : results.size();
        int contentH = (count + cols - 1) / cols * (cardH + gap) - gap;
        int max = Math.max(0, contentH - gh);
        scrollTarget = Math.max(0, Math.min(max, scrollTarget - (float) scroll * 34f));
        scrollY = to(scrollY, scrollTarget, 16f);
        if (!mine && !loading && count > 0 && count < total && scrollTarget > max - 150) load(asked, count);

        ctx.enableScissor(px + 4, gy - 1, px + pw - 4, gy + gh);
        if (!mine && loading && count == 0) skeleton(ctx, px + 10, gy, cardW, cardH, gap, cols, gh, open);
        for (int i = 0; i < count; i++) {
            int y = gy + i / cols * (cardH + gap) - Math.round(scrollY);
            if (y + cardH < gy || y > gy + gh) continue;
            float in = appear(shownAt + Math.min(i, 12) * 0.02f, 0.22f);
            Ui.fade = open * in * (!mine && loading && !asked.equals(q) ? 0.5f : 1f);
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(0, (1 - in) * 8);
            int x = px + 10 + i % cols * (cardW + gap);
            if (mine) row(ctx, packs.get(i), x, y, cardW, cardH, inArea);
            else card(ctx, results.get(i), x, y, cardW, cardH, inArea);
            ctx.getMatrices().popMatrix();
        }
        Ui.fade = open;
        if (mine && count == 0) {
            Ui.ctext(ctx, q.isEmpty() ? "No pack yet. Install one from Browse!" : "No pack found.", px + pw / 2, gy + gh / 2 - 4, Ui.DIM);
        }
        ctx.disableScissor();
        scrollbar(ctx, px + pw - 8, gy, gh, contentH, max, scrollY);

        int fy = py + ph - 21, room = pw - 20;
        if (dirty()) {
            room -= 62;
            if (button(ctx, "Apply", px + pw - 64, fy, 54, 16, true)) pending = this::apply;
        } else if (mine) {
            room -= 84;
            if (button(ctx, "Open folder", px + pw - 86, fy, 76, 16, false)) Util.getOperatingSystem().open(mc.getResourcePackDir());
        }
        String foot = mine ? "Packs at the top of the list win." : !status.isEmpty() ? status : String.format(Locale.ROOT, "%,d packs", total);
        Ui.text(ctx, Ui.fit(foot, room), px + 10, fy + 4, Ui.DIM);
        ctx.getMatrices().popMatrix();
    }

    private void tabs(DrawContext ctx, int x, int y, int end) {
        int on = (int) enabled.stream().filter(id -> free(manager.getProfile(id))).count();
        String[] names = {"Browse", on > 0 ? "My packs (" + on + " on)" : "My packs"};
        for (int i = 0; i < 2; i++) {
            int w = Ui.tw(names[i]) + 16;
            if (pill(ctx, "tab" + i, names[i], x, y, w, mine == (i == 1))) tab(i == 1);
            x += w + 4;
        }
        if (mine) return;
        Ui.fill(ctx, x + 3, y + 2, x + 4, y + 12, 0x30FFFFFF);
        x += 11;
        for (int i = 0; i < FILTERS.length; i++) {
            int w = Ui.tw(FILTERS[i][0]) + 12;
            if (x + w > end) break;
            if (pill(ctx, "cat" + i, FILTERS[i][0], x, y, w, filter == i)) {
                filter = i;
                load(search.text.trim(), 0);
            }
            x += w + 1;
        }
    }

    private boolean pill(DrawContext ctx, String key, String label, int x, int y, int w, boolean active) {
        boolean hover = hov(x, y, w, 14);
        float t = hover(key, active);
        Ui.rrect(ctx, x, y, w, 14, 7, Ui.alpha(Ui.ACCENT, (int) (0x40 * t)));
        if (t > 0) Ui.rborder(ctx, x, y, w, 14, 7, Ui.alpha(Ui.ACCENT, (int) (255 * t)));
        Ui.ctext(ctx, label, x + w / 2, y + 3, active || hover ? Ui.TEXT : Ui.DIM);
        return pressed && hover && !active;
    }

    private float box(DrawContext ctx, String id, int x, int y, int w, int h, boolean hover) {
        float hot = hover(id, hover);
        if (hot > 0) Ui.glow(ctx, x, y, w, h, 8, Ui.alpha(Ui.ACCENT, (int) (0x40 * hot)));
        Ui.rrect(ctx, x, y, w, h, 6, Ui.mix(Ui.CARD, Ui.CARD_HOVER, hot));
        Ui.rborder(ctx, x, y, w, h, 6, Ui.mix(Ui.BORDER, Ui.alpha(Ui.ACCENT_LIGHT, 0xC0), hot));
        return hot;
    }

    /** Interrupteur d'un pack installe. */
    private void onOff(DrawContext ctx, String id, int x, int y, boolean inArea) {
        boolean on = enabled.contains(id);
        Ui.toggle(ctx, x, y, hover("on:" + id, on));
        if (inArea && hov(x - 4, y - 4, 30, 19)) {
            tooltip = on ? "Turn off" : "Turn on";
            if (pressed) toggle(id);
        }
    }

    private void card(DrawContext ctx, JsonObject m, int x, int y, int w, int h, boolean inArea) {
        String id = m.get("project_id").getAsString();
        String title = plain(m.get("title").getAsString());
        box(ctx, id, x, y, w, h, inArea && hov(x, y, w, h));
        JsonElement url = m.get("icon_url");
        icon(ctx, id, url == null || url.isJsonNull() ? null : Icons.get(url.getAsString()), title, x + 7, y + 7, 30);
        int bx = x + w - 50, tw = bx - x - 50;
        Ui.text(ctx, Ui.fit(title, tw), x + 44, y + 7, Ui.TEXT);
        Ui.text(ctx, Ui.fit(plain(m.get("description").getAsString()), tw), x + 44, y + 19, Ui.DIM);
        String author = "  -  " + m.get("author").getAsString();
        String line = AddModsScreen.count(m.get("downloads").getAsLong()) + " downloads";
        if (Ui.tw(line + author) <= tw) line += author;
        Ui.text(ctx, Ui.fit(line, tw), x + 44, y + 31, Ui.FAINT);
        String pack = installed.get(id);
        if (pack != null) onOff(ctx, pack, bx + 14, y + 16, inArea);
        else {
            boolean mineNow = id.equals(busy);
            boolean click = button(ctx, mineNow ? percent + "%" : "Install", bx - 2, y + 14, 45, 16, true);
            if (click && inArea && busy == null) install(id, title);
        }
    }

    private void row(DrawContext ctx, ResourcePackProfile p, int x, int y, int w, int h, boolean inArea) {
        String id = p.getId();
        boolean on = enabled.contains(id);
        String title = name(p);
        box(ctx, "row:" + id, x, y, w, h, inArea && hov(x, y, w, h));
        icon(ctx, id, Icons.local("pack:" + id, () -> picture(p)), title, x + 5, y + 5, 24);
        int tw = w - 110;
        Ui.text(ctx, Ui.fit(title, tw), x + 36, y + 7, on ? Ui.TEXT : Ui.SOFT);
        boolean fits = p.getCompatibility().isCompatible();
        String about = fits ? plain(p.getDescription().getString()) : "Made for another Minecraft version, it may look wrong.";
        Ui.text(ctx, Ui.fit(about, tw), x + 36, y + 19, fits ? Ui.DIM : Ui.ACCENT_LIGHT);
        if (on) {
            if (arrow(ctx, x + w - 68, y + 9, -1, inArea)) move(id, 1);
            if (arrow(ctx, x + w - 52, y + 9, 1, inArea)) move(id, -1);
        }
        onOff(ctx, id, x + w - 30, y + 12, inArea);
    }

    /** Fleche dessinee : -1 vers le haut, 1 vers le bas. */
    private boolean arrow(DrawContext ctx, int x, int y, int way, boolean inArea) {
        boolean hover = inArea && hov(x, y, 15, 16);
        if (hover) {
            Ui.rrect(ctx, x, y, 15, 16, 4, 0x20FFFFFF);
            tooltip = way < 0 ? "Higher priority" : "Lower priority";
        }
        for (int i = 0; i < 4; i++) {
            int ly = way < 0 ? y + 6 + i : y + 9 - i;
            Ui.fill(ctx, x + 7 - i, ly, x + 8 + i, ly + 1, hover ? Ui.TEXT : Ui.DIM);
        }
        return pressed && hover;
    }
}
