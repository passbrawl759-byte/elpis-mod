package com.elpisclient;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Vignettes des cosmetiques, calculees hors du thread du jeu et une seule fois par ouverture de la garde-robe. */
final class Thumbs {
    static final int SIZE = 128;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "elpis-thumbs");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final Map<String, Identifier> READY = new HashMap<>();
    private static final Set<String> ASKED = new HashSet<>();
    private static int session;

    private Thumbs() {}

    /** La vignette si elle est prete, sinon null et son calcul commence. */
    static Identifier get(Cosmetic c) {
        Identifier ready = READY.get(c.id);
        if (ready != null || !ASKED.add(c.id)) return ready;
        int mine = session;
        POOL.execute(() -> {
            if (mine != session) return;
            try {
                int[] argb = render(c);
                MinecraftClient mc = MinecraftClient.getInstance();
                mc.execute(() -> {
                    if (mine != session) return;
                    NativeImage img = new NativeImage(SIZE, SIZE, false);
                    for (int i = 0; i < argb.length; i++) img.setColorArgb(i % SIZE, i / SIZE, argb[i]);
                    Identifier id = Identifier.of("elpis", "thumb/" + c.id);
                    mc.getTextureManager().registerTexture(id, new Look.Smooth(img));
                    READY.put(c.id, id);
                });
            } catch (Exception e) { // un modele illisible garde une vignette vide
                System.err.println("[Elpis] Vignette impossible : " + c.id + " " + e);
            }
        });
        return null;
    }

    static void clear() {
        session++;
        READY.values().forEach(MinecraftClient.getInstance().getTextureManager()::destroyTexture);
        READY.clear();
        ASKED.clear();
    }

    // ---------- Rendu logiciel ----------

    private static final float[][] BODY = {{0, 0, 0, -4, -8, -4, 8, 8, 8}, {0, 0, 0, -4, 0, -2, 8, 12, 4}, {5, 2, 0, -1, -2, -2, 4, 12, 4},
            {-5, 2, 0, -3, -2, -2, 4, 12, 4}, {1.9f, 12, 0, -2, 0, -2, 4, 12, 4}, {-1.9f, 12, 0, -2, 0, -2, 4, 12, 4}};

    private static final class Canvas {
        final int[] argb = new int[SIZE * SIZE];
        final float[] depth = new float[SIZE * SIZE];
        NativeImage tex;
        float tw, th;
    }

    static int[] render(Cosmetic c) throws Exception {
        boolean back = c.slot.equals("back");
        float zoom = switch (c.slot) {
            case "head" -> SIZE / 24f;
            case "face" -> SIZE / 17f;
            case "back" -> c.cat.equals("wings") ? SIZE / 47f : SIZE / 26f;
            case "hands" -> SIZE / 18f;
            default -> SIZE / 16f;
        };
        float cy = switch (c.slot) {
            case "head" -> -7;
            case "face" -> -4;
            case "back" -> 4;
            case "hands" -> 6;
            default -> 18;
        };
        Matrix4f view = new Matrix4f().translation(SIZE / 2f, SIZE / 2f, 0).scale(zoom).rotateX(-0.25f)
                .rotateY(back ? (float) Math.PI + 0.55f : -0.5f).translate(0, -cy, back ? -2 : 0);
        Canvas to = new Canvas();
        Arrays.fill(to.depth, 1e9f);
        for (float[] b : BODY) box(to, new Matrix4f(view).translate(b[0], b[1], b[2]), b[3], b[4], b[5], b[6], b[7], b[8], 0, 0, 0, false);
        JsonArray size = c.json.getAsJsonArray("size");
        to.tw = size.get(0).getAsFloat();
        to.th = size.get(1).getAsFloat();
        try (NativeImage tex = NativeImage.read(new ByteArrayInputStream(Base64.getDecoder().decode(c.json.get("tex").getAsString())))) {
            to.tex = tex;
            for (JsonElement e : c.json.getAsJsonArray("parts")) {
                JsonObject part = e.getAsJsonObject();
                Matrix4f m = new Matrix4f(view);
                switch (part.get("bone").getAsString()) {
                    case "larm" -> m.translate(5, 2, 0);
                    case "rarm" -> m.translate(-5, 2, 0);
                    case "lleg" -> m.translate(1.9f, 12, 0);
                    case "rleg" -> m.translate(-1.9f, 12, 0);
                    default -> { }
                }
                part(to, m, part);
            }
        }
        return to.argb;
    }

    private static void part(Canvas to, Matrix4f parent, JsonObject part) {
        float[] p = Cosmetic.numbers(part, "p"), r = Cosmetic.numbers(part, "r");
        Matrix4f m = new Matrix4f(parent).translate(p[0], p[1], p[2])
                .rotateZYX((float) Math.toRadians(r[2]), (float) Math.toRadians(r[1]), (float) Math.toRadians(r[0]));
        boolean glow = part.has("glow") && part.get("glow").getAsBoolean();
        if (part.has("b")) for (JsonElement e : part.getAsJsonArray("b")) {
            JsonObject b = e.getAsJsonObject();
            float[] o = Cosmetic.numbers(b, "o"), s = Cosmetic.numbers(b, "s"), uv = Cosmetic.numbers(b, "uv");
            box(to, m, o[0], o[1], o[2], s[0], s[1], s[2], b.has("g") ? b.get("g").getAsFloat() : 0, uv[0], uv[1], glow);
        }
        if (part.has("c")) for (JsonElement e : part.getAsJsonArray("c")) part(to, m, e.getAsJsonObject());
    }

    private static void box(Canvas to, Matrix4f m, float x, float y, float z, float w, float h, float d, float g, float u, float v, boolean glow) {
        float x0 = x - g, y0 = y - g, z0 = z - g, x1 = x + w + g, y1 = y + h + g, z1 = z + d + g;
        face(to, m, x0, y0, z0, x1, y0, z0, x0, y1, z0, u + d, v + d, w, h, glow ? 1.05f : 0.95f);
        face(to, m, x1, y0, z1, x0, y0, z1, x1, y1, z1, u + d + w + d, v + d, w, h, glow ? 1.05f : 0.95f);
        face(to, m, x1, y0, z0, x1, y0, z1, x1, y1, z0, u + d + w, v + d, d, h, glow ? 1.05f : 0.78f);
        face(to, m, x0, y0, z1, x0, y0, z0, x0, y1, z1, u, v + d, d, h, glow ? 1.05f : 0.78f);
        face(to, m, x0, y0, z1, x1, y0, z1, x0, y0, z0, u + d, v, w, d, 1.05f);
        face(to, m, x0, y1, z0, x1, y1, z0, x0, y1, z1, u + d + w, v, w, d, glow ? 1.05f : 0.62f);
    }

    private static void face(Canvas to, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz, float dx, float dy, float dz,
                             float u, float v, float w, float h, float light) {
        Vector3f a = m.transformPosition(ax, ay, az, new Vector3f());
        Vector3f e = m.transformPosition(bx, by, bz, new Vector3f()).sub(a), f = m.transformPosition(dx, dy, dz, new Vector3f()).sub(a);
        float det = e.x * f.y - e.y * f.x;
        if (Math.abs(det) < 1e-6f) return;
        float left = a.x + Math.min(0, e.x) + Math.min(0, f.x), top = a.y + Math.min(0, e.y) + Math.min(0, f.y);
        float right = a.x + Math.max(0, e.x) + Math.max(0, f.x), bottom = a.y + Math.max(0, e.y) + Math.max(0, f.y);
        for (int py = Math.max(0, (int) top); py <= Math.min(SIZE - 1, bottom); py++) {
            for (int px = Math.max(0, (int) left); px <= Math.min(SIZE - 1, right); px++) {
                float x = px + 0.5f - a.x, y = py + 0.5f - a.y;
                float s = (x * f.y - y * f.x) / det, t = (e.x * y - e.y * x) / det;
                if (s < 0 || t < 0 || s >= 1 || t >= 1) continue;
                float z = a.z + s * e.z + t * f.z;
                int i = py * SIZE + px;
                if (z >= to.depth[i]) continue;
                int color = 0xFF4A4149; // le corps, discret derriere l'article
                if (to.tex != null) {
                    int tx = (int) ((u + s * w) * to.tex.getWidth() / to.tw), ty = (int) ((v + t * h) * to.tex.getHeight() / to.th);
                    if (tx < 0 || ty < 0 || tx >= to.tex.getWidth() || ty >= to.tex.getHeight()) continue;
                    color = to.tex.getColorArgb(tx, ty);
                    if (color >>> 24 < 26) continue;
                }
                to.depth[i] = z;
                to.argb[i] = 0xFF000000 | lit(color >> 16, light) << 16 | lit(color >> 8, light) << 8 | lit(color, light);
            }
        }
    }

    private static int lit(int channel, float light) {
        return Math.min(255, (int) ((channel & 255) * light));
    }
}
