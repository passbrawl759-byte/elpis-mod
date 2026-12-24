package com.elpisclient;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Parle avec le launcher (sur ce PC uniquement) pour les comptes et les skins. */
public final class LauncherBridge {
    private static final String PORT = System.getProperty("elpis.port");
    private static final String KEY = System.getProperty("elpis.key");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public static CompletableFuture<JsonObject> get(String path) {
        return send(path, null);
    }

    public static CompletableFuture<JsonObject> post(String path, JsonObject body) {
        return send(path, body.toString());
    }

    private static CompletableFuture<JsonObject> send(String path, String body) {
        if (PORT == null || KEY == null) return CompletableFuture.completedFuture(error("Update Elpis Client"));
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + PORT + path))
                .timeout(Duration.ofSeconds(60))
                .header("x-elpis-key", KEY);
        if (body != null) b.POST(HttpRequest.BodyPublishers.ofString(body));
        return HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString())
                .thenApply(r -> JsonParser.parseString(r.body()).getAsJsonObject())
                .exceptionally(e -> error("Keep the Elpis launcher open"));
    }

    private static JsonObject error(String message) {
        JsonObject o = new JsonObject();
        o.addProperty("ok", false);
        o.addProperty("error", message);
        return o;
    }
}
