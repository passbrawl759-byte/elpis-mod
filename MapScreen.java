package com.elpisclient;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

/** Carte plein ecran : glisser pour se deplacer, molette pour zoomer, clic droit pour poser un waypoint. */
final class MapScreen extends ElpisScreen {
    private static final Identifier TEXTURE = Identifier.of("elpis", "dynamic/map");
    private static float blocks = 3; // pixels d'interface par bloc, garde d'une ouverture a l'autre

    private double x;
    private double z;
    private float zoom = blocks;
    private boolean follow = true;
    private boolean dragging;
    private int lastX;
    private int lastY;
    private NativeImageBackedTexture texture;
    private String shown = "";
    private long painted;

    MapScreen() {
        super("Map");
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void removed() {
        blocks = zoom;
        mc.getTextureManager().destroyTexture(TEXTURE);
        texture = null;
    }

    @Override
    protected void frame(DrawContext ctx) {
        if (mc.player == null || mc.world == null) {
            pending = this::close;
            return;
        }
        ElpisModule m = ModRegistry.get("minimap");
        if (Keys.pressed(m.s("open").intValue())) pending = this::close;
        if (follow) {
            x = mc.player.getX();
            z = mc.player.getZ();
        }
        boolean bar = my > height - 34;
        if (scroll != 0) zoomAt((float) Math.pow(1.25, scroll));
        if (pressed && !bar) dragging = true;
        if (!down) dragging = false;
        if (dragging && !pressed && (mx != lastX || my != lastY)) {
            follow = false;
            x -= (mx - lastX) / (double) zoom;
            z -= (my - lastY) / (double) zoom;
        }
        lastX = mx;
        lastY = my;

        paint(m);
        ctx.fill(0, 0, width, height, 0xFF17141A);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, 0f, 0f, width, height, texture.getImage().getWidth(),
                texture.getImage().getHeight(), texture.getImage().getWidth(), texture.getImage().getHeight());

        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !(e instanceof LivingEntity) || e.isInvisible() || !Reach.seen(e)) continue;
            if (e instanceof PlayerEntity ? !m.s("players").bool() : m.s("mobs").intValue() == 0) continue;
            float ex = sx(e.getX()), ey = sy(e.getZ());
            if (ex > 0 && ex < width && ey > 0 && ey < height) MiniMap.entity(ctx, e, ex, ey, m.s("mobs").intValue() == 2);
        }
        for (WaypointManager.Waypoint w : WaypointManager.here(mc)) {
            if (w.hidden) continue;
            int wx = Math.round(sx(w.x + 0.5)), wy = Math.round(sy(w.z + 0.5));
            if (wx < -40 || wx > width + 40 || wy < -20 || wy > height + 20) continue;
            WaypointRenderer.marker(ctx, wx, wy, 3, WaypointManager.colorOf(w));
            String name = w.name + "  " + WaypointManager.distText(WaypointManager.distance(mc, w));
            float tw = HudDraw.width(name, 7, true);
            HudDraw.rect(ctx, wx - tw / 2 - 4, wy - 17, tw + 8, 10, 5, 0xC00B0B0E);
            HudDraw.text(ctx, name, wx - tw / 2, wy - 12, 7, true, Ui.TEXT);
        }
        MiniMap.arrow(ctx, sx(mc.player.getX()), sy(mc.player.getZ()), 14, (float) Math.toRadians(mc.player.getYaw() + 180), Ui.ACCENT);

        int bx = (int) Math.floor(x + (mx - width / 2.0) / zoom), bz = (int) Math.floor(z + (my - height / 2.0) / zoom);
        Integer by = MapData.height(bx, bz);
        if (rpressed && !bar) {
            WaypointManager.add(mc, null, bx, by == null ? mc.player.getBlockY() : by + 1, bz);
        }
        panel(ctx, bx, by, bz);
    }

    private void panel(DrawContext ctx, int bx, Integer by, int bz) {
        // Position sous la souris
        boolean hide = ModRegistry.isOn("streamer_mode") && ModRegistry.get("streamer_mode").s("coords").bool();
        String at = hide ? "hidden" : bx + ", " + (by == null ? "?" : by) + ", " + bz;
        String what = "Not explored yet";
        if (by != null) {
            BlockPos p = new BlockPos(bx, by, bz);
            what = mc.world.isPosLoaded(p) ? mc.world.getBlockState(p).getBlock().getName().getString() + "  -  " + ModRegistry.biome(mc, p) : "Too far to read";
        }
        float w = Math.max(HudDraw.width(at, 9, true), HudDraw.width(what, 7, false)) + 20;
        HudDraw.rect(ctx, 8, 8, w, 28, 9, 0xD00B0B0E);
        HudDraw.ring(ctx, 8, 8, w, 28, 9, 0x1CFFFFFF);
        HudDraw.text(ctx, at, 18, 17, 9, true, Ui.TEXT);
        HudDraw.text(ctx, what, 18, 28, 7, false, 0xFFC9C9D1);

        String[] labels = {"-", "+", "Center on me", "3D view", "Waypoints", "Close"};
        int[] ws = {20, 20, 80, 56, 66, 48};
        int total = -4;
        for (int i : ws) total += i + 4;
        int left = (width - total) / 2;
        int y = height - 28;
        HudDraw.rect(ctx, left - 6, y - 5, total + 12, 28, 9, 0xD00B0B0E);
        for (int i = 0; i < labels.length; i++) {
            if (button(ctx, labels[i], left, y, ws[i], 18, i == 3)) act(i);
            left += ws[i] + 4;
        }
        Ui.ctext(ctx, "Drag to move  -  scroll to zoom  -  right-click to add a waypoint", width / 2, y - 18, 0xD0FFFFFF);
    }

    private void act(int i) {
        switch (i) {
            case 0 -> zoomAt(0.7f, width / 2, height / 2);
            case 1 -> zoomAt(1.4f, width / 2, height / 2);
            case 2 -> follow = true;
            case 3 -> pending = () -> mc.setScreen(new Map3DScreen());
            case 4 -> pending = () -> mc.setScreen(new WaypointsScreen(null));
            default -> pending = this::close;
        }
    }

    private void zoomAt(float by) {
        zoomAt(by, mx, my);
    }

    /** Le bloc sous la souris reste sous la souris. */
    private void zoomAt(float by, int ax, int ay) {
        float next = Math.max(0.5f, Math.min(32, zoom * by));
        if (!follow) {
            x += (ax - width / 2.0) * (1 / zoom - 1 / next);
            z += (ay - height / 2.0) * (1 / zoom - 1 / next);
        }
        zoom = next;
    }

    private float sx(double wx) {
        return width / 2f + (float) (wx - x) * zoom;
    }

    private float sy(double wz) {
        return height / 2f + (float) (wz - z) * zoom;
    }

    private void paint(ElpisModule m) {
        int w = mc.getWindow().getFramebufferWidth(), h = mc.getWindow().getFramebufferHeight();
        while (w > 2000) { // ecrans 4K : moitie moins de points, meme lisibilite
            w /= 2;
            h /= 2;
        }
        long now = System.currentTimeMillis();
        String place = x + "," + z + "," + zoom + "," + w + "," + h;
        String key = place + "," + MapData.version;
        if (key.equals(shown) || shown.startsWith(place) && now - painted < 150) return;
        shown = key;
        painted = now;
        if (texture == null || texture.getImage().getWidth() != w || texture.getImage().getHeight() != h) {
            texture = new NativeImageBackedTexture(() -> "elpis map", new NativeImage(Math.max(1, w), Math.max(1, h), false));
            mc.getTextureManager().registerTexture(TEXTURE, texture);
        }
        MapData.paint(texture.getImage(), MapData.View.north(x, z, zoom * w / (double) width), m.s("detail").intValue() == 0,
                m.s("relief").bool(), m.s("grid").bool(), null);
        texture.upload();
    }
}