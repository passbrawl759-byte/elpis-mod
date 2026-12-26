package com.elpisclient;

import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class CapeManager {
    private static final String SERVER = ElpisAuth.SERVER + "/capes";
    private static final Map<String, AssetInfo.TextureAsset> TEXTURES = new HashMap<>();
    private static volatile Map<String, String> others = Map.of();
    private static volatile String mine = "none";
    private static volatile String myName = "";

    public static final String[] NAMES = {"elpis", "etoile", "cerisier", "chrome", "elpis_chrome", "sakura", "lys", "arbre", "vague", "ciel", "trou_noir", "katana", "pigeon", "cochons", "canard", "zzz", "essential", "cortisol_bas", "cortisol_haut"};

    static {
        for (String n : NAMES) {
            TEXTURES.put(n, new AssetInfo.TextureAssetInfo(
                    Identifier.of("elpis", "cape/" + n),
                    Identifier.of("elpis", "textures/cape/" + n + ".png")));
        }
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
            String cape = "none";
            try {
                cape = Files.readString(FabricLoader.getInstance().getGameDir().resolve("elpis-cape.txt")).trim();
            } catch (Exception ignored) {
            }
            mine = TEXTURES.containsKey(cape) ? cape : "none";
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
