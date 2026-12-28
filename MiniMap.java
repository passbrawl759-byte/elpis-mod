package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Mini-carte : terrain autour du joueur, zoom, waypoints, creatures et boussole. */
final class MiniMap {
    private static final Identifier TEXTURE = Identifier.of("elpis", "dynamic/minimap");
    private static final Identifier ARROW = Identifier.of("elpis", "shape/map_arrow");
    private static final float LINE = 9;
    private static ElpisModule mod;
    private static NativeImageBackedTexture texture;
    private static byte[] mask;
    private static String maskKey = "";
    private static long painted;
    private static MapData.View view = MapData.View.north(0, 0, 1);
    private static float zoom; // zoom affiche, glisse vers le reglage
    private static boolean arrowReady;

    private MiniMap() {}

    static void register() {
        mod = ModRegistry.get("minimap").tick(MiniMap::tick).draw(MiniMap::draw)
                .set(Setting.slider("size", "Map size", 60, 220, 5, 110, ""),
                        Setting.slider("zoom", "Zoom", 1, 10, 1, 4, ""),
                        Setting.choice("shape", "Shape", 0, "Square", "Round"),
                        Setting.choice("detail", "Blocks", 0, "Textures", "Flat colors"),
                        Setting.bool("relief", "Height shading", true),
                        Setting.bool("rotate", "Turn with me", true),
                        Setting.bool("waypoints", "Show waypoints", true),
                        Setting.choice("mobs", "Show mobs", 1, "Off", "Dots", "Icons"),
                        Setting.bool("players", "Show players (some servers forbid it)", false),
                        Setting.bool("grid", "Chunk grid", false),
                        Setting.bool("letters", "Show N, E, S, W", true),
                        Setting.bool("coords", "Show coordinates", true),
                        Setting.bool("biome", "Show biome", true),
                        Setting.bool("time", "Show game time", false),
                        Setting.color("border", "Border color", 0xFFFFFFFF),
                        Setting.slider("border_alpha", "Border opacity", 0, 100, 5, 25, "%"),
                        Setting.slider("alpha", "Map opacity", 30, 100, 5, 100, "%"),
                        Setting.choice("rate", "Refresh", 1, "30 / s", "60 / s", "Every frame"),
                        Setting.key("in", "Zoom in", GLFW.GLFW_KEY_PAGE_UP),
                        Setting.key("out", "Zoom out", GLFW.GLFW_KEY_PAGE_DOWN),
                        Setting.key("open", "Open the big map", GLFW.GLFW_KEY_M))
                .boxScale().at(0.995f, 0.012f);
    }

    /** Pixels d'interface par bloc, du plus loin (0,5) au plus pres (16). */
    static float blockSize(float level) {
        return 0.5f * (float) Math.pow(2, (level - 1) * 5 / 9.0);
    }

    private static void tick(MinecraftClient mc) {
        if (ExtraMods.pressed(mc, mod.s("in").intValue())) step(1);
        if (ExtraMods.pressed(mc, mod.s("out").intValue())) step(-1);
        if (ExtraMods.pressed(mc, mod.s("open").intValue())) mc.setScreen(new MapScreen());
    }

    private static void step(int by) {
        Setting z = mod.s("zoom");
        z.set(z.value + by);
        ElpisConfig.save();
    }

    // ---------- Widget ----------

    private static int[] draw(DrawContext c, MinecraftClient mc, ElpisModule m) {
        int size = m.s("size").intValue();
        boolean circle = m.s("shape").intValue() == 1;
        float wanted = blockSize(m.s("zoom").floatValue());
        if (zoom <= 0) zoom = wanted;

        float g = Ui.scale() * c.getMatrices().m00;
        int px = MathHelper.clamp(Math.round(size * g), 32, 700);
        long now = System.nanoTime();
        long wait = new long[] {33_000_000L, 16_000_000L, 0}[m.s("rate").intValue()];
        if (now - painted >= wait || texture == null || texture.getImage().getWidth() != px) {
            zoom += (wanted - zoom) * Math.min(1f, (now - painted) / 90_000_000f);
            if (Math.abs(wanted - zoom) < 0.01f) zoom = wanted;
            painted = now;
            paint(mc, m, px, size, circle);
        }

        int opacity = (int) (m.s("alpha").value * 2.55);
        HudDraw.rect(c, 0, 0, size, size, circle ? size / 2f : 7, Ui.alpha(0x0B0B0E, opacity / 2));
        c.drawTexture(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, 0f, 0f, size, size, px, px, px, px, Ui.alpha(0xFFFFFF, opacity));

        float half = size / 2f;
        if (m.s("mobs").intValue() > 0 || m.s("players").bool()) entities(c, mc, m, half, circle);
        if (m.s("waypoints").bool()) {
            for (WaypointManager.Waypoint w : WaypointManager.here(mc)) {
                if (w.hidden) continue;
                float[] p = place(w.x + 0.5, w.z + 0.5, half);
                clamp(p, half - 5, circle);
                WaypointRenderer.marker(c, Math.round(p[0]), Math.round(p[1]), 2, WaypointManager.colorOf(w));
            }
        }
        arrow(c, half, half, 9, arrowAngle(mc), Ui.ACCENT);
        HudDraw.ring(c, 0, 0, size, size, circle ? half : 7, Ui.alpha(m.s("border").color(), (int) (m.s("border_alpha").value * 2.55)));
        if (m.s("letters").bool()) letters(c, half, circle);
        return new int[] {size, Math.round(size + info(c, mc, m, size))};
    }

    private static void paint(MinecraftClient mc, ElpisModule m, int px, int size, boolean circle) {
        if (texture == null || texture.getImage().getWidth() != px) {
            texture = new NativeImageBackedTexture(() -> "elpis minimap", new NativeImage(px, px, false));
            mc.getTextureManager().registerTexture(TEXTURE, texture); // ferme l'ancienne
        }
        String key = px + (circle ? "o" : "s");
        if (!key.equals(maskKey)) {
            maskKey = key;
            mask = mask(px, circle ? px / 2.0 : 7.0 * px / size);
        }
        Vec3d at = mc.player.getLerpedPos(mc.getRenderTickCounter().getTickProgress(true));
        double scale = zoom * px / size;
        if (m.s("rotate").bool()) {
            double yaw = Math.toRadians(mc.player.getYaw());
            view = new MapData.View(at.x, at.z, -Math.cos(yaw), -Math.sin(yaw), -Math.sin(yaw), Math.cos(yaw), scale);
        } else {
            view = MapData.View.north(at.x, at.z, scale);
        }
        MapData.paint(texture.getImage(), view, m.s("detail").intValue() == 0, m.s("relief").bool(), m.s("grid").bool(), mask);
        texture.upload();
    }

    /** Forme lisse : 0 dehors, 255 dedans. */
    private static byte[] mask(int px, double r) {
        byte[] out = new byte[px * px];
        for (int i = 0; i < out.length; i++) {
            double x = i % px + 0.5, y = i / px + 0.5;
            double dx = Math.max(0, Math.max(r - x, x - (px - r))), dy = Math.max(0, Math.max(r - y, y - (px - r)));
            out[i] = (byte) (255 * MathHelper.clamp(r - Math.hypot(dx, dy) + 0.5, 0, 1));
        }
        return out;
    }

    /** Position d'un point du monde dans le widget. */
    private static float[] place(double x, double z, float half) {
        double dx = x - view.x(), dz = z - view.z();
        return new float[] {half + (float) (dx * view.rx() + dz * view.rz()) * zoom, half - (float) (dx * view.ux() + dz * view.uz()) * zoom};
    }

    /** Ramene un point sur le bord. Vrai s'il etait dehors. */
    private static boolean clamp(float[] p, float r, boolean circle) {
        float half = r + 5, x = p[0] - half, y = p[1] - half;
        float over = circle ? (float) Math.hypot(x, y) / r : Math.max(Math.abs(x), Math.abs(y)) / r;
        if (over <= 1) return false;
        p[0] = half + x / over;
        p[1] = half + y / over;
        return true;
    }

    private static void entities(DrawContext c, MinecraftClient mc, ElpisModule m, float half, boolean circle) {
        boolean players = m.s("players").bool();
        int mobs = m.s("mobs").intValue();
        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !(e instanceof LivingEntity) || e.isInvisible() || e instanceof ArmorStandEntity) continue;
            boolean player = e instanceof PlayerEntity;
            if (player ? !players : mobs == 0) continue;
            if (Math.abs(e.getY() - mc.player.getY()) > 32 || !Reach.seen(e)) continue;
            float[] p = place(e.getX(), e.getZ(), half);
            if (clamp(p, half - 4, circle)) continue;
            entity(c, e, p[0], p[1], mobs == 2);
        }
    }

    /** Tete du joueur, oeuf de la creature ou point de couleur. */
    static void entity(DrawContext c, Entity e, float x, float y, boolean icons) {
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x, y);
        SpawnEggItem egg = icons ? SpawnEggItem.forEntity(e.getType()) : null;
        if (e instanceof AbstractClientPlayerEntity p) {
            c.fill(-4, -4, 4, 4, 0xFFFFFFFF);
            PlayerSkinDrawer.draw(c, p.getSkin(), -3, -3, 6);
        } else if (egg != null) {
            c.getMatrices().scale(0.5f, 0.5f);
            c.drawItem(new ItemStack(egg), -8, -8);
        } else {
            HudDraw.rect(c, -2, -2, 4, 4, 2, 0xD0000000);
            HudDraw.rect(c, -1.5f, -1.5f, 3, 3, 1.5f, e instanceof Monster ? 0xFFFF4B4B : 0xFF6FE37A);
        }
        c.getMatrices().popMatrix();
    }

    private static float arrowAngle(MinecraftClient mc) {
        return mod.s("rotate").bool() ? 0 : (float) Math.toRadians(mc.player.getYaw() + 180);
    }

    /** Fleche du joueur. Angle 0 : vers le haut. */
    static void arrow(DrawContext c, float x, float y, int size, float angle, int color) {
        if (!arrowReady) {
            arrowReady = true;
            int n = 64;
            NativeImage img = new NativeImage(n, n, false);
            for (int i = 0; i < n * n; i++) {
                double u = (i % n + 0.5) / n * 2 - 1, v = (i / n + 0.5) / n;
                double inside = Math.min((v - 0.06) * 0.8 - Math.abs(u) * 0.98 + 0.02, 0.95 - v - (1 - Math.abs(u)) * 0.24);
                int a = (int) (255 * MathHelper.clamp(inside * n / 2 + 0.5, 0, 1));
                boolean edge = inside < 0.13;
                img.setColorArgb(i % n, i / n, a << 24 | (edge ? 0xFFFFFF : 0x000000));
            }
            // Deux images : le contour blanc et le coeur, teinte par la couleur
            NativeImage core = new NativeImage(n, n, false);
            for (int i = 0; i < n * n; i++) {
                int p = img.getColorArgb(i % n, i / n);
                core.setColorArgb(i % n, i / n, (p & 0xFFFFFF) == 0 ? p | 0xFFFFFF : 0x00FFFFFF);
                img.setColorArgb(i % n, i / n, p | 0xFFFFFF);
            }
            var textures = MinecraftClient.getInstance().getTextureManager();
            textures.registerTexture(ARROW, new Look.Smooth(img));
            textures.registerTexture(ARROW.withSuffixedPath("_core"), new Look.Smooth(core));
        }
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x, y);
        c.getMatrices().rotate(angle);
        c.getMatrices().scale(size / 16f, size / 16f);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, ARROW, -8, -8, 0f, 0f, 16, 16, 64, 64, 64, 64, 0xFFFFFFFF);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, ARROW.withSuffixedPath("_core"), -8, -8, 0f, 0f, 16, 16, 64, 64, 64, 64, color);
        c.getMatrices().popMatrix();
    }

    private static void letters(DrawContext c, float half, boolean circle) {
        double[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int i = 0; i < 4; i++) {
            float[] p = {half + (float) (dirs[i][0] * view.rx() + dirs[i][1] * view.rz()) * 9999,
                    half - (float) (dirs[i][0] * view.ux() + dirs[i][1] * view.uz()) * 9999};
            clamp(p, half - 5, circle);
            String s = "NESW".substring(i, i + 1);
            HudDraw.rect(c, p[0] - 4.5f, p[1] - 4.5f, 9, 9, 4.5f, i == 0 ? Ui.ACCENT : 0xB00B0B0E);
            HudDraw.text(c, s, p[0] - HudDraw.width(s, 6.4f, true) / 2, p[1], 6.4f, true, 0xFFFFFFFF);
        }
    }

    /** Textes sous la carte, dans une petite pilule. Renvoie la hauteur ajoutee. */
    private static float info(DrawContext c, MinecraftClient mc, ElpisModule m, int size) {
        List<String> lines = new ArrayList<>();
        if (m.s("coords").bool()) {
            boolean hide = ModRegistry.isOn("streamer_mode") && ModRegistry.get("streamer_mode").s("coords").bool();
            lines.add(hide ? "hidden" : mc.player.getBlockX() + ", " + mc.player.getBlockY() + ", " + mc.player.getBlockZ());
        }
        if (m.s("biome").bool()) lines.add(ModRegistry.biome(mc, mc.player.getBlockPos()));
        if (m.s("time").bool()) {
            long t = (mc.world.getTimeOfDay() + 6000L) % 24000L;
            lines.add(String.format(Locale.ROOT, "%02d:%02d", t / 1000, t % 1000 * 60 / 1000));
        }
        if (lines.isEmpty()) return 0;
        float w = 0;
        for (int i = 0; i < lines.size(); i++) {
            lines.set(i, HudDraw.fit(lines.get(i), 7, true, size - 8));
            w = Math.max(w, HudDraw.width(lines.get(i), 7, true));
        }
        float h = lines.size() * LINE + 4;
        HudDraw.rect(c, size / 2f - w / 2 - 6, size + 3, w + 12, h, 6, 0xB00B0B0E);
        for (int i = 0; i < lines.size(); i++) {
            float lw = HudDraw.width(lines.get(i), 7, true);
            HudDraw.text(c, lines.get(i), size / 2f - lw / 2, size + 3 + 2 + LINE * (i + 0.5f), 7, true, i == 0 ? 0xFFFFFFFF : 0xFFC9C9D1);
        }
        return h + 3;
    }
}