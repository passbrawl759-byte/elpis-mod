package com.elpisclient;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

/** Dessine les widgets HUD des mods a leur position (deplacable avec "Edit HUD"). */
public final class HudRenderer {
    /** Vrai dans l'editeur et les reglages : un widget vide montre un exemple. */
    static boolean sampling;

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
        sampling = sample;
        boolean live = mc.player != null && mc.world != null;
        int[] wh = null;
        if (m.drawFn != null) {
            if (live) {
                wh = m.drawFn.draw(ctx, mc, m);
                if (wh == null && sample) wh = drawText(ctx, m, m.name);
            }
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
        sampling = false;
        Ui.round = round;
        if (measure && wh != null && wh[0] > 0 && wh[1] > 0) {
            m.lastW = wh[0];
            m.lastH = wh[1];
        }
    }

    /** Rouge, orange ou vert selon une note de 0 a 1. */
    static int rate(double v) {
        return v < 0.25 ? 0xFFFF5555 : v < 0.55 ? 0xFFFFD84D : 0xFF6FE37A;
    }

    /** Boite de texte standard : une ligne par \n, avec le style choisi dans les reglages du mod. */
    public static int[] drawText(DrawContext ctx, ElpisModule m, String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean elpis = m.s("font").intValue() == 1;
        int label = m.s("label").intValue();
        int pad = m.has("pad") ? m.s("pad").intValue() : 4;
        String[] lines = text.split("\n");
        float w = 0;
        for (int i = 0; i < lines.length; i++) {
            if (label == 1) lines[i] = lines[i].substring(lines[i].indexOf(": ") < 0 ? 0 : lines[i].indexOf(": ") + 2);
            if (label == 2) lines[i] = "[" + lines[i] + "]";
            w = Math.max(w, width(lines[i], elpis));
        }
        ItemStack stack = m.s("icon").bool() ? m.iconFn != null && mc.player != null ? m.iconFn.apply(mc) : m.stack() : ItemStack.EMPTY;
        int left = pad + (stack.isEmpty() ? 0 : 13);
        int bw = (int) Math.ceil(left + w + pad);
        int h = lines.length * 10 + Math.max(0, pad - 4) * 2 + 2;
        int r = new int[] {0, 3, 99}[m.has("corners") ? m.s("corners").intValue() : 1];
        if (m.s("bg").bool()) {
            Ui.rrect(ctx, 0, 0, bw, h, r, Ui.alpha(m.s("bg_color").color(), (int) (m.s("bg_alpha").value * 2.55)));
        }
        if (m.s("border").bool()) Ui.rborder(ctx, 0, 0, bw, h, r, m.s("border_color").color());
        if (!stack.isEmpty()) {
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(pad - 1, h / 2f - 5.6f);
            ctx.getMatrices().scale(0.7f, 0.7f);
            ctx.drawItem(stack, 0, 0);
            ctx.getMatrices().popMatrix();
        }
        int color = m.has("text_color") ? m.s("text_color").color() : 0xFFFFFFFF;
        if (m.rateFn != null && m.s("auto_color").bool() && mc.player != null) {
            Double v = m.rateFn.apply(mc);
            if (v != null && v >= 0) color = rate(v);
        }
        for (int i = 0; i < lines.length; i++) {
            line(ctx, m, lines[i], left, (h - lines.length * 10) / 2 + 1 + i * 10, color, elpis);
        }
        return new int[] {bw, h};
    }

    private static float width(String s, boolean elpis) {
        return elpis ? HudDraw.width(s, 8, true) : Ui.tw(s);
    }

    /** Une ligne : le nom avant les deux-points prend sa propre couleur, la valeur prend l'effet. */
    private static void line(DrawContext ctx, ElpisModule m, String s, float x, int y, int color, boolean elpis) {
        boolean shadow = m.s("shadow").bool();
        int effect = m.s("effect").intValue();
        int cut = s.indexOf(": ") < 0 ? 0 : s.indexOf(": ") + 2;
        if (cut > 0) {
            String name = s.substring(0, cut);
            put(ctx, name, x, y, m.s("label_color").color(), shadow, elpis);
            x += width(name, elpis);
            s = s.substring(cut);
        }
        double t = System.currentTimeMillis() % 100_000 / 1000.0;
        if (effect == 2) color = Ui.mix(color, 0xFF808080, (float) (0.35 + 0.35 * Math.sin(t * 5)));
        if (effect != 1) {
            put(ctx, s, x, y, color, shadow, elpis);
            return;
        }
        for (int i = 0; i < s.length(); i++) {
            String one = s.substring(i, i + 1);
            put(ctx, one, x, y, 0xFF000000 | java.awt.Color.HSBtoRGB((float) (t * 0.25 - i * 0.035), 0.65f, 1f), shadow, elpis);
            x += width(one, elpis);
        }
    }

    private static void put(DrawContext ctx, String s, float x, int y, int color, boolean shadow, boolean elpis) {
        if (elpis) {
            if (shadow) HudDraw.text(ctx, s, x + 0.5f, y + 4.5f, 8, true, 0x90000000);
            HudDraw.text(ctx, s, x, y + 4, 8, true, color);
        } else if (shadow) {
            Ui.textShadow(ctx, s, Math.round(x), y, color);
        } else {
            Ui.text(ctx, s, Math.round(x), y, color);
        }
    }
}