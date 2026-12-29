package com.elpisclient;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Connexion directe au serveur Elpis, ouverte en jeu : les emotes des autres joueurs arrivent tout de suite. */
final class EmoteLink implements WebSocket.Listener {
    private static volatile WebSocket socket;
    private static long retryAt;
    private final StringBuilder text = new StringBuilder();

    static void start() {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "elpis-emotes");
            t.setDaemon(true);
            return t;
        }).scheduleWithFixedDelay(() -> check(http), 5, 5, TimeUnit.SECONDS);
    }

    private static void check(HttpClient http) {
        WebSocket ws = socket;
        if (!CosmeticManager.inWorld() || ws != null && ws.isOutputClosed()) {
            if (ws != null) ws.abort();
            socket = null;
            return;
        }
        if (ws != null || System.currentTimeMillis() < retryAt) return;
        retryAt = System.currentTimeMillis() + 20_000;
        try {
            String token = ElpisAuth.token(http);
            if (token == null) return;
            ws = http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(60))
                    .buildAsync(URI.create(ElpisAuth.SERVER.replaceFirst("^http", "ws")), new EmoteLink()).join();
            JsonObject hello = new JsonObject();
            hello.addProperty("t", "dancer");
            hello.addProperty("token", token);
            ws.sendText(hello.toString(), true).join();
            socket = ws;
        } catch (RuntimeException ignored) {
            // Serveur injoignable : nouvel essai dans 20 secondes
        }
    }

    /** Annonce l'emote du joueur, ou sa fin avec null. */
    static void send(String id) {
        WebSocket ws = socket;
        if (ws == null) return;
        JsonObject m = new JsonObject();
        m.addProperty("t", "emote");
        if (id != null) m.addProperty("id", id);
        ws.sendText(m.toString(), true);
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
        text.append(data);
        ws.request(1);
        if (!last) return null;
        String all = text.toString();
        text.setLength(0);
        try {
            JsonObject m = JsonParser.parseString(all).getAsJsonObject();
            String t = m.get("t").getAsString();
            if (t.equals("auth")) {
                ElpisAuth.expired();
                ws.abort();
                socket = null;
            } else if (t.equals("emote") || t.equals("emotes")) {
                MinecraftClient.getInstance().execute(() -> Emotes.received(m));
            }
        } catch (RuntimeException ignored) {
            // Message inconnu : une version plus recente du serveur
        }
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
        lost(ws);
        return null;
    }

    @Override
    public void onError(WebSocket ws, Throwable error) {
        lost(ws);
    }

    private static void lost(WebSocket ws) {
        if (socket == ws) socket = null;
        MinecraftClient.getInstance().execute(Emotes::clearOthers);
    }
}
