package com.elpisclient;

import com.elpisclient.mixin.SessionAccessor;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.SocialInteractionsManager;
import net.minecraft.client.session.ProfileKeys;
import net.minecraft.client.session.Session;
import net.minecraft.client.session.report.AbuseReportContext;
import net.minecraft.client.session.report.ReporterEnvironment;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Changement de compte depuis le menu principal, sans fermer le jeu. */
public class AccountScreen extends ElpisScreen {
    private final ElpisTitleScreen parent;
    private JsonArray accounts = new JsonArray();
    private String status = "Loading...";
    private boolean busy;

    public AccountScreen(ElpisTitleScreen parent) {
        super("Accounts");
        this.parent = parent;
        LauncherBridge.get("/accounts").thenAccept(r -> mc.execute(() -> {
            if (r.get("ok").getAsBoolean()) {
                accounts = r.getAsJsonArray("accounts");
                status = "Add accounts in the launcher";
            } else {
                status = r.get("error").getAsString();
            }
        }));
    }

    @Override
    public void close() {
        mc.setScreen(parent);
    }

    @Override
    protected void frame(DrawContext ctx) {
        int pw = 220, rh = 24;
        int rows = Math.max(1, Math.min(accounts.size(), (height - 90) / rh));
        int ph = rows * rh + 48;
        int px = (width - pw) / 2;
        int py = Math.max(2, (height - ph - 24) / 2);
        Ui.glow(ctx, px, py, pw, ph, 16, 0x60000000);
        Ui.rrect(ctx, px, py, pw, ph, 9, Ui.PANEL);
        Ui.rborder(ctx, px, py, pw, ph, 9, 0x38FFFFFF);
        Ui.ctext(ctx, "Accounts", width / 2, py + 9, Ui.TEXT);

        int max = Math.max(0, accounts.size() - rows);
        offset = Math.max(0, Math.min(max, offset - (int) Math.signum(scroll)));
        for (int i = 0; i < rows && offset + i < accounts.size(); i++) {
            JsonObject a = accounts.get(offset + i).getAsJsonObject();
            String name = a.get("name").getAsString();
            boolean current = name.equals(mc.getSession().getUsername());
            int y = py + 24 + i * rh;
            if (button(ctx, current ? name + "  (active)" : name, px + 10, y, pw - 20, 20, current)
                    && !current && !busy) {
                switchTo(a.get("id").getAsString(), name);
            }
        }
        Ui.ctext(ctx, Ui.fit(status, pw - 10), width / 2, py + ph - 14, Ui.DIM);
        if (button(ctx, "Back", width / 2 - 40, Math.min(height - 20, py + ph + 4), 80, 18, false)) pending = this::close;
    }

    private int offset;

    private void switchTo(String id, String name) {
        busy = true;
        status = "Switching to " + name + "...";
        JsonObject body = new JsonObject();
        body.addProperty("id", id);
        LauncherBridge.post("/switch", body).thenAcceptAsync(r -> {
            if (!r.get("ok").getAsBoolean()) {
                fail(r.get("error").getAsString());
                return;
            }
            apply(r.get("name").getAsString(), r.get("uuid").getAsString(), r.get("token").getAsString());
        }).exceptionally(e -> {
            fail("Could not switch account");
            return null;
        });
    }

    private void fail(String message) {
        mc.execute(() -> {
            status = message;
            busy = false;
        });
    }

    /** Appele hors du fil du jeu (appels reseau), puis applique tout d'un coup. */
    private void apply(String name, String rawUuid, String token) {
        UUID uuid = UUID.fromString(rawUuid.replace("-", "")
                .replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
        Session session = new Session(name, uuid, token, Optional.empty(), Optional.empty());
        YggdrasilAuthenticationService auth = new YggdrasilAuthenticationService(mc.getNetworkProxy());
        ProfileResult profile = auth.createMinecraftSessionService().fetchProfile(uuid, true);

        UserApiService api = UserApiService.OFFLINE;
        UserApiService.UserProperties properties = UserApiService.OFFLINE_PROPERTIES;
        try {
            api = auth.createUserApiService(token);
            properties = api.fetchProperties();
        } catch (Exception e) {
            // Services Mojang injoignables : le compte marche quand meme
        }
        UserApiService service = api;
        UserApiService.UserProperties props = properties;

        mc.execute(() -> {
            SessionAccessor a = (SessionAccessor) mc;
            a.elpis$session(session);
            a.elpis$gameProfileFuture(CompletableFuture.completedFuture(profile));
            a.elpis$userApiService(service);
            a.elpis$userPropertiesFuture(CompletableFuture.completedFuture(props));
            a.elpis$socialInteractionsManager(new SocialInteractionsManager(mc, service));
            // Cles de chat du nouveau compte, sinon les serveurs refusent les messages
            a.elpis$profileKeys(ProfileKeys.create(service, session, mc.runDirectory.toPath()));
            a.elpis$abuseReportContext(AbuseReportContext.create(ReporterEnvironment.ofIntegratedServer(), service));
            status = "Now playing as " + name;
            busy = false;
        });
    }
}
