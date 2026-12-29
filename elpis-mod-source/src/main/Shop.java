package com.elpisclient;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Boutique du serveur Elpis vue du jeu : credits, articles possedes et portes. C'est le serveur qui decide de tout. */
final class Shop {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "elpis-shop");
        t.setDaemon(true);
        return t;
    });

    // Thread du jeu seulement
    static boolean ready, busy, sellsEmotes;
    static int credits;
    static String message = "";
    static List<String> worn = List.of();
    private static Set<String> owned = Set.of();
    private static String owner = "";

    private Shop() {}

    static boolean owns(Emote e) {
        return e.price == 0 || mine() && owned.contains(e.id);
    }

    static boolean owns(Cosmetic c) {
        return mine() && owned.contains(c.id);
    }

    /** Un autre compte a pu etre choisi depuis le menu. */
    private static boolean mine() {
        return owner.equals(MinecraftClient.getInstance().getSession().getUsername());
    }

    static void refresh() {
        if (!mine()) ready = false;
        call("/shop", null);
    }

    static void buy(String id) {
        JsonObject body = new JsonObject();
        body.addProperty("id", id);
        call("/shop/buy", body);
    }

    /** id null : enlever ce qui est porte a cet endroit. */
    static void equip(String slot, String id) {
        JsonObject body = new JsonObject();
        body.addProperty("slot", slot);
        if (id != null) body.addProperty("id", id);
        call("/shop/equip", body);
    }

    private static void call(String path, JsonObject body) {
        if (busy) return;
        busy = true;
        message = ready ? "" : "Contacting the server...";
        String name = MinecraftClient.getInstance().getSession().getUsername();
        THREAD.execute(() -> {
            JsonObject answer = null;
            String problem;
            try {
                HttpResponse<String> res = ask(path, body);
                if (res != null && res.statusCode() == 401) { // jeton perime : une seule nouvelle verification
                    ElpisAuth.expired();
                    res = ask(path, body);
                }
                problem = res == null ? "Your Minecraft account could not be verified" : switch (res.statusCode()) {
                    case 200 -> "";
                    case 402 -> "Not enough credits";
                    case 403 -> "You do not own this item";
                    case 503 -> "The shop is closed for a moment, try again soon";
                    default -> "The server refused (" + res.statusCode() + ")";
                };
                if (problem.isEmpty()) answer = JsonParser.parseString(res.body()).getAsJsonObject();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                problem = "The server is not answering, try again";
            }
            JsonObject got = answer;
            String said = problem;
            MinecraftClient.getInstance().execute(() -> {
                busy = false;
                message = said;
                if (got != null) read(name, got);
            });
        });
    }

    private static HttpResponse<String> ask(String path, JsonObject body) throws Exception {
        String token = ElpisAuth.token(HTTP);
        if (token == null) return null;
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(ElpisAuth.SERVER + path)).timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + token);
        if (body != null) req.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        return HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    static void read(String name, JsonObject shop) {
        Set<String> all = new HashSet<>();
        for (JsonElement e : shop.getAsJsonArray("owned")) all.add(e.getAsString());
        sellsEmotes = shop.has("emotes"); // absent tant que le serveur n'est pas mis a jour
        if (sellsEmotes) for (JsonElement e : shop.getAsJsonArray("emotes")) all.add(e.getAsString());
        owned = all;
        owner = name;
        credits = shop.get("credits").getAsInt();
        worn = shop.getAsJsonArray("worn").asList().stream().map(JsonElement::getAsString).toList();
        ready = true;
        CosmeticManager.dress(name, worn);
    }
}
