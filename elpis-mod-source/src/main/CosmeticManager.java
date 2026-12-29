package com.elpisclient;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.entity.player.PlayerEntity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

/** Cosmetiques des joueurs Elpis, et signal de jeu qui fait gagner des Elpis Credits. */
public final class CosmeticManager {
    private static final long AFK_AFTER = 120_000;       // sans clavier ni souris pendant 2 minutes : AFK
    private static final long CATALOG_RETRY = 60_000;    // article publie depuis : on relit le catalogue
    private static volatile Map<String, Cosmetic> catalog = Map.of();
    private static volatile Map<String, List<Cosmetic>> worn = Map.of();
    /** Ce que porte le personnage de la garde-robe. */
    static List<Cosmetic> preview = List.of();
    private static volatile long dressedAt;
    private static volatile long lastInput;
    private static volatile boolean inWorld;
    private static long catalogAt;
    private static double mouseX, mouseY;
    private static int keys;

    private CosmeticManager() {}

    public static void start() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> player) helper.register(new CosmeticFeature(player));
        });
        LivingEntityFeatureRenderEvents.ALLOW_CAPE_RENDER.register(state ->
                wornBy(state.id).stream().noneMatch(c -> c.hideCape));

        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "elpis-cosmetics");
            t.setDaemon(true);
            return t;
        }).scheduleWithFixedDelay(() -> refresh(http), 3, 15, TimeUnit.SECONDS);
    }

    /** Vraies actions du joueur seulement : etre deplace par l'eau ou un wagonnet ne compte pas. */
    static void tick(MinecraftClient mc) {
        inWorld = mc.world != null && mc.player != null;
        int now = 0;
        for (KeyBinding key : mc.options.allKeys) now = now * 31 + (key.isPressed() ? 1 : 0);
        double x = mc.mouse.getX(), y = mc.mouse.getY();
        if (x != mouseX || y != mouseY || now != keys) lastInput = System.currentTimeMillis();
        mouseX = x;
        mouseY = y;
        keys = now;
    }

    static boolean inWorld() {
        return inWorld;
    }

    static Collection<Cosmetic> all() {
        return catalog.values();
    }

    static Cosmetic get(String id) {
        return catalog.get(id);
    }

    /** Le joueur vient de changer de tenue : on le voit sans attendre le prochain releve. */
    static void dress(String name, List<String> ids) {
        dressedAt = System.currentTimeMillis();
        Map<String, List<Cosmetic>> next = new HashMap<>(worn);
        next.put(name.toLowerCase(Locale.ROOT), ids.stream().map(CosmeticManager::get).filter(Objects::nonNull).toList());
        worn = next;
    }

    private static void refresh(HttpClient http) {
        try {
            if (inWorld && System.currentTimeMillis() - lastInput < AFK_AFTER) {
                String token = ElpisAuth.token(http);
                if (token != null && send(http, HttpRequest.newBuilder(URI.create(ElpisAuth.SERVER + "/play"))
                        .header("Authorization", "Bearer " + token)
                        .POST(HttpRequest.BodyPublishers.noBody())).statusCode() == 401) ElpisAuth.expired();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Serveur injoignable : ce temps ne sera pas compte
        }
        try {
            if (catalog.isEmpty()) loadCatalog(http);
            long asked = System.currentTimeMillis();
            JsonObject body = json(send(http, HttpRequest.newBuilder(URI.create(ElpisAuth.SERVER + "/worn"))));
            if (body.asMap().values().stream().flatMap(v -> v.getAsJsonArray().asList().stream())
                    .anyMatch(id -> !catalog.containsKey(id.getAsString()))
                    && System.currentTimeMillis() - catalogAt > CATALOG_RETRY) loadCatalog(http);
            Map<String, List<Cosmetic>> next = new HashMap<>();
            Map<String, Cosmetic> known = catalog;
            body.entrySet().forEach(e -> next.put(e.getKey(), e.getValue().getAsJsonArray().asList().stream()
                    .map(id -> known.get(id.getAsString())).filter(Objects::nonNull).toList()));
            if (asked > dressedAt) worn = next;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Serveur injoignable : on garde les derniers cosmetiques connus
        }
    }

    private static void loadCatalog(HttpClient http) throws Exception {
        catalogAt = System.currentTimeMillis();
        readCatalog(json(send(http, HttpRequest.newBuilder(URI.create(ElpisAuth.SERVER + "/cosmetics")))));
    }

    static void readCatalog(JsonObject body) {
        Map<String, Cosmetic> next = new LinkedHashMap<>(catalog); // les modeles deja construits sont gardes
        body.getAsJsonArray("items").forEach(e -> next.computeIfAbsent(
                e.getAsJsonObject().get("id").getAsString(), id -> new Cosmetic(e.getAsJsonObject())));
        catalog = next;
    }

    /** Pour les tests automatiques : habille un joueur sans serveur. */
    static void wear(String name, String... ids) {
        List<Cosmetic> list = new ArrayList<>();
        for (String id : ids) list.add(Objects.requireNonNull(catalog.get(id), id));
        worn = Map.of(name.toLowerCase(Locale.ROOT), list);
    }

    private static HttpResponse<InputStream> send(HttpClient http, HttpRequest.Builder request) throws Exception {
        return http.send(request.timeout(Duration.ofSeconds(60)).header("Accept-Encoding", "gzip").build(),
                HttpResponse.BodyHandlers.ofInputStream());
    }

    private static JsonObject json(HttpResponse<InputStream> res) throws Exception {
        try (InputStream raw = res.body()) {
            if (res.statusCode() != 200) throw new IllegalStateException("code " + res.statusCode());
            boolean gzip = res.headers().firstValue("Content-Encoding").orElse("").equals("gzip");
            return JsonParser.parseReader(new InputStreamReader(gzip ? new GZIPInputStream(raw) : raw, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    static List<Cosmetic> wornBy(int entityId) {
        if (entityId == Emotes.PREVIEW) return preview;
        if (worn.isEmpty()) return List.of();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || !(mc.world.getEntityById(entityId) instanceof PlayerEntity player)) return List.of();
        return worn.getOrDefault(player.getGameProfile().name().toLowerCase(Locale.ROOT), List.of());
    }
}