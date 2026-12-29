package com.elpisclient;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Prouve au serveur Elpis que ce compte est bien celui du joueur.
 * Mojang sert de temoin : le jeton Microsoft n'est jamais envoye au serveur Elpis.
 */
public final class ElpisAuth {
    static final String SERVER = "https://elpis-server-0zuu.onrender.com";
    private static final String MOJANG = "https://sessionserver.mojang.com/session/minecraft/join";
    private static String token;
    private static String owner = "";
    private static long retryAt;

    private ElpisAuth() {}

    /** Jeton Elpis du compte actuel, ou null s'il n'a pas pu etre verifie. A appeler hors du thread du jeu. */
    static synchronized String token(HttpClient http) {
        Session session = MinecraftClient.getInstance().getSession();
        if (!session.getUsername().equals(owner)) { // compte change depuis le menu en jeu
            owner = session.getUsername();
            token = null;
            retryAt = 0;
        }
        if (token != null || System.currentTimeMillis() < retryAt || session.getUuidOrNull() == null) return token;
        retryAt = System.currentTimeMillis() + 60_000;
        try {
            String serverId = post(http, SERVER + "/auth/start", new JsonObject()).get("serverId").getAsString();
            JsonObject join = new JsonObject();
            join.addProperty("accessToken", session.getAccessToken());
            join.addProperty("selectedProfile", session.getUuidOrNull().toString().replace("-", ""));
            join.addProperty("serverId", serverId);
            post(http, MOJANG, join);
            JsonObject finish = new JsonObject();
            finish.addProperty("name", owner);
            finish.addProperty("serverId", serverId);
            token = post(http, SERVER + "/auth/finish", finish).get("token").getAsString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Serveur ou Mojang injoignable : nouvel essai dans une minute
        }
        return token;
    }

    /** Le serveur a refuse le jeton : on se reverifiera. */
    static synchronized void expired() {
        token = null;
    }

    private static JsonObject post(HttpClient http, String url, JsonObject body) throws Exception {
        HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() / 100 != 2) throw new IllegalStateException("code " + res.statusCode());
        return res.body().isEmpty() ? new JsonObject() : JsonParser.parseString(res.body()).getAsJsonObject();
    }
}
