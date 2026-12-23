package com.elpisclient;

import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Sait qui joue avec Elpis Client et ajoute le logo E devant le pseudo. */
public final class UsersManager {
    private static final String SERVER = "https://elpis-server-0zuu.onrender.com/users";
    private static final String LOGO = "\uF3E1";
    private static volatile Set<String> users = Set.of();
    private static volatile String myName = "";

    public static void start() {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "elpis-users");
            t.setDaemon(true);
            return t;
        }).scheduleWithFixedDelay(() -> refresh(http), 2, 15, TimeUnit.SECONDS);
    }

    private static void refresh(HttpClient http) {
        try {
            myName = MinecraftClient.getInstance().getSession().getUsername().toLowerCase(Locale.ROOT);
            HttpRequest req = HttpRequest.newBuilder(URI.create(SERVER + "?name=" + myName))
                    .timeout(Duration.ofSeconds(60)).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return;
            Set<String> next = new HashSet<>();
            JsonParser.parseString(res.body()).getAsJsonArray().forEach(e -> next.add(e.getAsString()));
            users = next;
        } catch (Exception ignored) {
            // Serveur injoignable : on garde la derniere liste connue
        }
    }

    public static boolean isElpis(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        return key.equals(myName) || users.contains(key);
    }

    public static Text withLogo(Text original) {
        // Blanc : sinon la couleur d'equipe teinterait le logo
        return Text.empty()
                .append(Text.literal(LOGO).formatted(Formatting.WHITE))
                .append(" ")
                .append(original);
    }
}
