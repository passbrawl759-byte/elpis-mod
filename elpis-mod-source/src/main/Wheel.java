package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

/** La roue d'emotes : huit parts de verre autour d'une fleur de cerisier. Sert en jeu et dans la garde-robe. */
final class Wheel {
    private static final int TEX = 512;
    private static final double INNER = 0.36;
    private static final Identifier FILL = Identifier.of("elpis", "shape/wedge"), EDGE = Identifier.of("elpis", "shape/wedge_edge");
    private static boolean built;
    private static int lastPage;

    int page = lastPage;
    private float turn; // la page qui arrive tourne jusqu'a sa place
    private final float[] hot = new float[Emotes.SLOTS];

    void turnPage(int by) {
        page = lastPage = Math.floorMod(page + by, Emotes.PAGES);
        turn = Math.signum(by);
    }

    /** Numero de la part sous la souris, ou -1. beyond : la direction suffit, meme hors de la roue. */
    int at(float cx, float cy, float r, double mx, double my, boolean beyond) {
        double dx = mx - cx, dy = my - cy, d = Math.hypot(dx, dy);
        if (d < r * INNER || !beyond && d > r) return -1;
        return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dy)) / 45), Emotes.SLOTS);
    }

    /** Milieu d'une part. */
    static float[] middle(float cx, float cy, float r, int i) {
        double a = Math.toRadians(i * 45);
        return new float[] {cx + (float) Math.sin(a) * r * 0.69f, cy - (float) Math.cos(a) * r * 0.69f};
    }

    /** open : 0 a 1 pendant l'ouverture. skip : la part en train d'etre deplacee, ou -1. */
    void draw(ElpisScreen s, DrawContext ctx, float cx, float cy, float r, float open, int hovered, int skip) {
        build();
        turn = s.to(turn, 0, 11);
        float spin = (1 - open) * -0.9f + turn * 0.6f;
        petals(ctx, cx, cy, r, open, s.age);
        for (int i = 0; i < Emotes.SLOTS; i++) {
            hot[i] = s.to(hot[i], i == hovered ? 1 : 0, 16);
            float size = r / 256f * (0.6f + 0.4f * open) * (1 + 0.05f * hot[i]);
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(cx, cy);
            ctx.getMatrices().rotate((float) Math.toRadians(i * 45) + spin);
            ctx.getMatrices().scale(size);
            Emote e = Emotes.slot(page * Emotes.SLOTS + i);
            wedge(ctx, FILL, Ui.mix(e == null ? 0x70100C10 : 0xC8171116, Ui.alpha(Ui.ACCENT, 0xE8), hot[i]));
            wedge(ctx, EDGE, Ui.mix(e == null ? 0x30FFFFFF : 0x55FFFFFF, Ui.alpha(Ui.ACCENT_LIGHT, 0xFF), hot[i]));
            ctx.getMatrices().popMatrix();
        }
        float show = open * (1 - Math.abs(turn)), was = Ui.fade;
        Ui.fade = was * show;
        for (int i = 0; i < Emotes.SLOTS && show > 0.02f; i++) {
            Emote e = i == skip ? null : Emotes.slot(page * Emotes.SLOTS + i);
            float[] m = middle(cx, cy, r * (0.8f + 0.2f * open) * (1 + 0.04f * hot[i]), i);
            if (e == null) {
                Ui.icon(ctx, "plus", Math.round(m[0]) - 4, Math.round(m[1]) - 4, Ui.mix(0x60FFFFFF, Ui.TEXT, hot[i]));
                continue;
            }
            boolean mine = Shop.owns(e);
            Doll.draw(ctx, e, s.age + i * 0.3f, m[0], m[1], r / 96f * (1 + 0.14f * hot[i]), -0.45f, mine ? 0xFFFFFFFF : 0x90909090);
        }
        Ui.fade = was;
    }

    /** Une fleur de cerisier au centre et des petales qui tournent autour de la roue. */
    private static void petals(DrawContext ctx, float cx, float cy, float r, float open, float age) {
        float time = Look.anim() ? age : 0;
        for (int i = 0; i < 5; i++) {
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(cx, cy);
            ctx.getMatrices().rotate((float) (i * Math.PI * 2 / 5 + time * 0.25 + (1 - open) * 2));
            ctx.getMatrices().translate(0, -r * 0.17f * open);
            Ui.petal(ctx, Math.max(2, Math.round(r * 0.32f * open)), Ui.alpha(Ui.ACCENT_LIGHT, 0xB0));
            ctx.getMatrices().popMatrix();
        }
        for (int i = 0; i < 14; i++) {
            double a = i * 2.399 + time * (0.12 + i % 3 * 0.05), far = r * (1.04 + 0.16 * Math.abs(Math.sin(i * 1.7 + time * 0.6))) * open;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(cx + (float) (Math.cos(a) * far), cy + (float) (Math.sin(a) * far));
            ctx.getMatrices().rotate((float) (a * 3 + time));
            Ui.petal(ctx, Math.max(2, Math.round(r * (0.05f + i % 4 * 0.012f))), Ui.alpha(Ui.ACCENT_LIGHT, 0xA0));
            ctx.getMatrices().popMatrix();
        }
    }

    void dots(DrawContext ctx, int cx, int y) {
        for (int i = 0; i < Emotes.PAGES; i++) Ui.rrect(ctx, cx - Emotes.PAGES * 5 + i * 10 + (i == page ? 0 : 1), y, i == page ? 8 : 6, 4, 99, i == page ? Ui.ACCENT : 0x50FFFFFF);
    }

    private static void wedge(DrawContext ctx, Identifier id, int color) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, -128, -256, 0f, 0f, 256, 256, TEX, TEX, TEX, TEX, Ui.faded(color));
    }

    /** Une part vue de face, pointe en bas au centre de la roue, avec des coins arrondis. */
    private static void build() {
        if (built) return;
        built = true;
        NativeImage fill = new NativeImage(TEX, TEX, false), edge = new NativeImage(TEX, TEX, false);
        double half = Math.toRadians(22.5), corner = 26, gap = 5;
        for (int y = 0; y < TEX; y++) {
            for (int x = 0; x < TEX; x++) {
                double dx = x + 0.5 - TEX / 2.0, dy = TEX - y - 0.5, r = Math.hypot(dx, dy);
                double side = r * Math.sin(half - Math.abs(Math.atan2(dx, dy))) - gap, radial = Math.min(TEX - 2 - r, r - TEX * INNER);
                double in = side < corner && radial < corner ? corner - Math.hypot(corner - side, corner - radial) : Math.min(side, radial);
                if (side < -corner || radial < -corner) in = -1;
                double body = Math.max(0, Math.min(1, in / 2)), line = body * Math.max(0, Math.min(1, (6 - in) / 2));
                double light = 0.72 + 0.28 * (r / TEX); // un peu plus dense vers le bord, comme du verre
                fill.setColorArgb(x, y, (int) (255 * body * light) << 24 | 0xFFFFFF);
                edge.setColorArgb(x, y, (int) (255 * line) << 24 | 0xFFFFFF);
            }
        }
        MinecraftClient.getInstance().getTextureManager().registerTexture(FILL, new Look.Smooth(fill));
        MinecraftClient.getInstance().getTextureManager().registerTexture(EDGE, new Look.Smooth(edge));
    }
}
