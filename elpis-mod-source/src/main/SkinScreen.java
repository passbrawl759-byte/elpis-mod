package com.elpisclient;

import com.elpisclient.mixin.SessionAccessor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** La garde-robe du launcher, directement dans le jeu. */
public class SkinScreen extends ElpisScreen {
    private record Skin(String id, String name, Identifier texture, boolean slim, boolean legacy) {
    }

    private final ElpisTitleScreen parent;
    private final List<Skin> skins = new ArrayList<>();
    private String status = "Loading...";
    private boolean busy;
    private int row;

    public SkinScreen(ElpisTitleScreen parent) {
        super("Skins");
        this.parent = parent;
        LauncherBridge.get("/skins").thenAccept(r -> mc.execute(() -> load(r)));
    }

    private void load(JsonObject r) {
        if (!r.get("ok").getAsBoolean()) {
            status = r.get("error").getAsString();
            return;
        }
        JsonArray list = r.getAsJsonArray("skins");
        for (JsonElement e : list) {
            JsonObject s = e.getAsJsonObject();
            try {
                byte[] png = Base64.getDecoder().decode(s.get("data").getAsString());
                NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
                boolean legacy = img.getHeight() == 32;
                // Bras fins : cette colonne est transparente
                boolean slim = !legacy && (img.getColorArgb(54, 20) >>> 24) == 0;
                String id = s.get("id").getAsString();
                Identifier tex = Identifier.of("elpis", "skin/" + id.toLowerCase().replaceAll("[^a-z0-9_]", "_"));
                mc.getTextureManager().registerTexture(tex, new NativeImageBackedTexture(() -> "elpis skin", img));
                skins.add(new Skin(id, s.get("name").getAsString(), tex, slim, legacy));
            } catch (Exception ignored) {
                // Fichier abime : on passe au suivant
            }
        }
        status = skins.isEmpty() ? "Import skins in the launcher first" : "Click a skin to wear it";
    }

    @Override
    public void close() {
        for (Skin s : skins) mc.getTextureManager().destroyTexture(s.texture());
        skins.clear();
        mc.setScreen(parent);
    }

    @Override
    protected void frame(DrawContext ctx) {
        int cols = 5, cw = 56, ch = 84, gap = 4;
        int rows = Math.max(1, Math.min((skins.size() + cols - 1) / cols, (height - 70) / (ch + gap)));
        int pw = cols * (cw + gap) + 12;
        int ph = rows * (ch + gap) + 42;
        int px = (width - pw) / 2;
        int py = Math.max(2, (height - ph - 24) / 2);
        Ui.glow(ctx, px, py, pw, ph, 16, 0x60000000);
        Ui.rrect(ctx, px, py, pw, ph, 9, Ui.PANEL);
        Ui.rborder(ctx, px, py, pw, ph, 9, 0x38FFFFFF);
        Ui.ctext(ctx, "Skins", width / 2, py + 9, Ui.TEXT);

        int max = Math.max(0, (skins.size() + cols - 1) / cols - rows);
        row = Math.max(0, Math.min(max, row - (int) Math.signum(scroll)));
        for (int i = row * cols; i < Math.min(skins.size(), (row + rows) * cols); i++) {
            Skin s = skins.get(i);
            int x = px + 8 + (i % cols) * (cw + gap);
            int y = py + 24 + (i / cols - row) * (ch + gap);
            boolean hover = hov(x, y, cw, ch);
            Ui.rrect(ctx, x, y, cw, ch, 5, hover ? Ui.CARD_HOVER : 0x50000000);
            Ui.rborder(ctx, x, y, cw, ch, 5, hover ? Ui.alpha(Ui.ACCENT_LIGHT, 0xC0) : 0x30FFFFFF);
            preview(ctx, s, x + (cw - 32) / 2, y + 5);
            Ui.ctext(ctx, Ui.fit(s.name(), cw - 4), x + cw / 2, y + ch - 11, Ui.TEXT);
            if (clicked(x, y, cw, ch) && !busy) wear(s);
        }
        Ui.ctext(ctx, Ui.fit(status, pw - 10), width / 2, py + ph - 13, Ui.DIM);
        if (button(ctx, "Back", width / 2 - 40, Math.min(height - 20, py + ph + 4), 80, 18, false)) pending = this::close;
    }

    /** Le personnage vu de face, a l'echelle 2 (32 x 64). */
    private void preview(DrawContext ctx, Skin s, int x, int y) {
        int arm = s.slim() ? 3 : 4;
        int th = s.legacy() ? 32 : 64;
        part(ctx, s, th, x + 8, y, 8, 8, 8, 8);
        part(ctx, s, th, x + 8, y, 40, 8, 8, 8);
        part(ctx, s, th, x + 8, y + 16, 20, 20, 8, 12);
        part(ctx, s, th, x + 8 - arm * 2, y + 16, 44, 20, arm, 12);
        part(ctx, s, th, x + 24, y + 16, s.legacy() ? 44 : 36, s.legacy() ? 20 : 52, arm, 12);
        part(ctx, s, th, x + 8, y + 40, 4, 20, 4, 12);
        part(ctx, s, th, x + 16, y + 40, s.legacy() ? 4 : 20, s.legacy() ? 20 : 52, 4, 12);
    }

    private void part(DrawContext ctx, Skin s, int th, int x, int y, int u, int v, int w, int h) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, s.texture(), x, y, u, v, w * 2, h * 2, w, h, 64, th);
    }

    private void wear(Skin s) {
        busy = true;
        status = "Applying " + s.name() + "...";
        JsonObject body = new JsonObject();
        body.addProperty("id", s.id());
        body.addProperty("variant", s.slim() ? "slim" : "classic");
        LauncherBridge.post("/skin", body).thenAcceptAsync(r -> {
            if (!r.get("ok").getAsBoolean()) {
                done(r.get("error").getAsString());
                return;
            }
            // Recharge le profil pour voir le nouveau skin des le prochain monde
            ProfileResult profile = new YggdrasilAuthenticationService(mc.getNetworkProxy())
                    .createMinecraftSessionService().fetchProfile(mc.getSession().getUuidOrNull(), true);
            mc.execute(() -> ((SessionAccessor) mc).elpis$gameProfileFuture(CompletableFuture.completedFuture(profile)));
            done("Skin changed!");
        }).exceptionally(e -> {
            done("Could not change the skin");
            return null;
        });
    }

    private void done(String message) {
        mc.execute(() -> {
            status = message;
            busy = false;
        });
    }
}
