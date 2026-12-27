package com.elpisclient;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Dessine les widgets HUD des mods a leur position (deplacable avec "Edit HUD"). */
public final class HudRenderer {
    private HudRenderer() {}

    public static void register() {
        HudRenderCallback.EVENT.register((ctx, tickCounter) -> render(ctx));
    }

    static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        CpsTracker.poll(mc);
        if (mc.player == null || mc.world == null) return;
        if (mc.options.hudHidden) return;
        if (mc.currentScreen instanceof HudEditorScreen) return;

        try {
            WaypointRenderer.render(ctx, mc);
        } catch (Exception e) {
            e.printStackTrace();
        }
        for (ElpisModule m : ModRegistry.ALL) {
            if (!m.enabled || !m.isHud()) continue;
            try {
                drawModule(ctx, mc, m, false);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    /** Position et taille actuelles d'un widget a l'ecran : {x, y, largeur, hauteur}. */
    public static float[] rect(MinecraftClient mc, ElpisModule m) {
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        float scale = m.scale();
        float w = Math.max(m.lastW, 18) * scale;
        float h = Math.max(m.lastH, 10) * scale;
        float x = Math.max(0, Math.min(m.hx * sw - (m.centered ? w / 2 : 0), sw - w));
        float y = Math.max(0, Math.min(m.hy * sh + m.drop, sh - h));
        return new float[] {x, y, w, h};
    }

    /**
     * Dessine un widget a sa place. sample = true (editeur) : montre le nom du mod quand il n'y a rien a afficher.
     */
    public static void drawModule(DrawContext ctx, MinecraftClient mc, ElpisModule m, boolean sample) {
        float[] r = rect(mc, m);
        float scale = m.scale();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(r[0], r[1]);
        ctx.getMatrices().scale(scale, scale);
        try {
            drawContent(ctx, mc, m, sample, true);
        } finally {
            ctx.getMatrices().popMatrix();
        }
    }

    /** Dessine le contenu du widget a l'origine (0,0) et memorise sa taille. */
    public static void drawContent(DrawContext ctx, MinecraftClient mc, ElpisModule m, boolean sample, boolean measure) {
        float round = Ui.round;
        Ui.round = 1f;
        boolean live = mc.player != null && mc.world != null;
        int[] wh = null;
        if (m.drawFn != null) {
            if (live) wh = m.drawFn.draw(ctx, mc, m);
            else if (sample) wh = drawText(ctx, m, m.name);
        } else if (m.textFn != null) {
            String t = "";
            if (live) {
                try {
                    t = m.textFn.apply(mc);
                } catch (Exception e) {
                    t = m.name;
                }
            }
            if ((t == null || t.isEmpty()) && sample) t = m.name;
            if (t != null && !t.isEmpty()) wh = drawText(ctx, m, t);
        } else if (sample) {
            wh = drawText(ctx, m, m.name);
        }
        Ui.round = round;
        if (measure && wh != null && wh[0] > 0 && wh[1] > 0) {
            m.lastW = wh[0];
            m.lastH = wh[1];
        }
    }

    /** Boite de texte standard (fond arrondi + texte, une ligne par \n). */
    public static int[] drawText(DrawContext ctx, ElpisModule m, String text) {
        String[] lines = text.split("\n");
        int w = 0;
        for (String l : lines) w = Math.max(w, Ui.tw(l));
        w += 8;
        int h = lines.length * 10 + 2;
        if (m.s("bg").bool()) {
            Ui.rrect(ctx, 0, 0, w, h, 3, Ui.alpha(0x000000, (int) (m.s("bg_alpha").value * 2.55)));
        }
        int col = m.has("text_color") ? m.s("text_color").color() : 0xFFFFFFFF;
        boolean shadow = m.s("shadow").bool();
        for (int i = 0; i < lines.length; i++) {
            if (shadow) Ui.textShadow(ctx, lines[i], 4, 2 + i * 10, col);
            else Ui.text(ctx, lines[i], 4, 2 + i * 10, col);
        }
        return new int[] {w, h};
    }
}
