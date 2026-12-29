package com.elpisclient;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class CapeManager {
    private static final String SERVER = ElpisAuth.SERVER + "/capes";
    private static final long LIST_EVERY = 600_000;
    private static final Map<String, AssetInfo.TextureAsset> TEXTURES = new ConcurrentHashMap<>();
    private static volatile Map<String, String> others = Map.of();
    private static volatile String mine = "none";
    private static volatile String myName = "";

    /** Une cape du menu : identifiant et nom affiche. */
    public record Entry(String id, String label) {}

    private static final String[] NAMES = {"elpis", "etoile", "cerisier", "chrome", "elpis_chrome", "sakura", "lys", "arbre", "vague", "ciel", "trou_noir", "katana", "pigeon", "cochons", "canard", "zzz", "essential", "cortisol_bas", "cortisol_haut"};

    private static volatile List<Entry> entries;             // capes disponibles, celles du panel admin d'abord
    private static volatile Set<String> online = Set.of();   // capes a telecharger depuis le serveur
    private static final Set<String> wanted = ConcurrentHashMap.newKeySet();
    private static final Set<String> failed = new HashSet<>();
    private static long listAt;

    static {
        List<Entry> all = new ArrayList<>();
        for (String n : NAMES) {
            TEXTURES.put(n, asset(n));
            all.add(new Entry(n, n.replace('_', ' ')));
        }
        entries = all;
    }

    private static AssetInfo.TextureAsset asset(String id) {
        return new AssetInfo.TextureAssetInfo(Identifier.of("elpis", "cape/" + id), Identifier.of("elpis", "textures/cape/" + id + ".png"));
    }

    public static List<Entry> entries() {
        return entries;
    }

    /** Texture prete a dessiner, ou null pendant qu'elle se telecharge. */
    public static Identifier texture(String id) {
        AssetInfo.TextureAsset cape = TEXTURES.get(id);
        if (cape == null && online.contains(id)) wanted.add(id);
        return cape == null ? null : cape.texturePath();
    }

    /** Pour l'apercu de la garde-robe : la cape Elpis, ou celle du compte sans cape Elpis. */
    static AssetInfo.TextureAsset asset(String id, AssetInfo.TextureAsset fallback) {
        texture(id);
        return TEXTURES.getOrDefault(id, fallback);
    }

    private static boolean available(String id) {
        return entries.stream().anyMatch(e -> e.id().equals(id));
    }

    /** Capes ajoutees, renommees ou supprimees depuis le panel admin. */
    private static void loadList(HttpClient http) throws Exception {
        if (System.currentTimeMillis() - listAt < LIST_EVERY) return;
        HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(SERVER + "/list"))
                .timeout(Duration.ofSeconds(60)).build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 200 && res.body().startsWith("{")) readList(JsonParser.parseString(res.body()).getAsJsonObject());
        listAt = System.currentTimeMillis();
    }

    static void readList(JsonObject body) {
        Map<String, Entry> builtIn = new java.util.LinkedHashMap<>();
        for (String n : NAMES) builtIn.put(n, new Entry(n, n.replace('_', ' ')));
        List<Entry> next = new ArrayList<>();
        Set<String> added = new HashSet<>();
        for (JsonElement e : body.getAsJsonArray("capes")) {
            JsonObject cape = e.getAsJsonObject();
            String id = cape.get("id").getAsString();
            if (!id.matches("[a-z_]{1,40}")) continue;
            String label = cape.has("name") ? cape.getAsJsonArray("name").get(1).getAsString() : null;
            if (cape.has("removed")) builtIn.remove(id);
            else if (builtIn.containsKey(id)) builtIn.computeIfPresent(id, (k, old) -> label == null ? old : new Entry(k, label));
            else if (cape.has("added")) {
                next.add(new Entry(id, label == null ? id : label));
                added.add(id);
            }
        }
        next.addAll(builtIn.values());
        online = added;
        entries = next;
    }

    private static void download(HttpClient http) throws InterruptedException {
        others.values().forEach(CapeManager::texture);
        texture(mine);
        for (String id : wanted) {
            wanted.remove(id);
            if (TEXTURES.containsKey(id) || failed.contains(id)) continue;
            try {
                HttpResponse<byte[]> res = http.send(HttpRequest.newBuilder(URI.create(SERVER + "/img/" + id))
                        .timeout(Duration.ofSeconds(60)).build(), HttpResponse.BodyHandlers.ofByteArray());
                if (res.statusCode() == 200) register(id, res.body());
            } catch (java.io.IOException ignored) {
                // Nouvel essai au prochain passage
            }
        }
    }

    static void register(String id, byte[] png) {
        NativeImage image;
        try {
            image = NativeImage.read(new ByteArrayInputStream(png));
        } catch (java.io.IOException | RuntimeException e) { // une image illisible ne doit jamais arreter le jeu
            failed.add(id);
            System.err.println("[Elpis] Cape illisible : " + id + " " + e);
            return;
        }
        AssetInfo.TextureAsset cape = asset(id);
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> {
            mc.getTextureManager().registerTexture(cape.texturePath(), new NativeImageBackedTexture(() -> "Elpis cape " + id, image));
            TEXTURES.put(id, cape);
        });
    }

    public static String mine() {
        return mine;
    }

    public static void select(String cape) {
        try {
            Files.writeString(FabricLoader.getInstance().getGameDir().resolve("elpis-cape.txt"), cape);
            mine = cape;
            myName = MinecraftClient.getInstance().getSession().getUsername().toLowerCase(Locale.ROOT);
        } catch (java.io.IOException ignored) {
        }
    }

    public static void start() {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "elpis-capes");
            t.setDaemon(true);
            return t;
        }).scheduleWithFixedDelay(() -> refresh(http), 2, 15, TimeUnit.SECONDS);
    }

    private static void refresh(HttpClient http) {
        try {
            loadList(http);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Serveur injoignable : on garde les capes connues
        }
        try {
            String cape = "none";
            try {
                cape = Files.readString(FabricLoader.getInstance().getGameDir().resolve("elpis-cape.txt")).trim();
            } catch (Exception ignored) {
            }
            mine = available(cape) ? cape : "none";
            myName = MinecraftClient.getInstance().getSession().getUsername().toLowerCase(Locale.ROOT);

            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(SERVER + "?name=" + myName + "&cape=" + mine))
                    .timeout(Duration.ofSeconds(60));
            String token = ElpisAuth.token(http);
            if (token != null) req.header("Authorization", "Bearer " + token);
            HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 401) ElpisAuth.expired();
            if (res.statusCode() != 200) return;
            Map<String, String> next = new HashMap<>();
            JsonParser.parseString(res.body()).getAsJsonObject().entrySet()
                    .forEach(e -> next.put(e.getKey(), e.getValue().getAsString()));
            others = next;
            // Cape publiee depuis la derniere lecture de la liste : on la relit au prochain passage
            if (next.values().stream().anyMatch(id -> !TEXTURES.containsKey(id) && !online.contains(id))
                    && System.currentTimeMillis() - listAt > 60_000) listAt = 0;
            download(http);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Serveur injoignable : on garde les dernières capes connues
        }
    }

    public static AssetInfo.TextureAsset capeFor(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        String cape = key.equals(myName) ? mine : others.get(key);
        return cape == null ? null : TEXTURES.get(cape);
    }
}
