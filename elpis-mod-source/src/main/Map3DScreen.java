package com.elpisclient;

import net.minecraft.client.gui.DrawContext;

/** Carte 3D plein ecran : tourner, se deplacer et zoomer autour du monde. */
final class Map3DScreen extends ElpisScreen {
    private final Map3D.Cam cam = new Map3D.Cam();
    private float dist;
    private boolean follow = true;
    private boolean spin;
    private boolean turning;
    private boolean sliding;
    private int lastX;
    private int lastY;
    private boolean ready;

    Map3DScreen() {
        super("3D Map");
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    /** Vue choisie d'avance (tests). */
    void look(float yaw, float pitch, float distance) {
        cam.yaw = yaw;
        cam.pitch = pitch;
        dist = distance;
    }

    private void home(ElpisModule m) {
        cam.yaw = mc.player.getYaw();
        cam.pitch = 38;
        dist = (m.s("radius").intValue() * 16 + 8) * 1.7f;
        follow = true;
    }

    @Override
    protected void frame(DrawContext ctx) {
        if (mc.player == null || mc.world == null) {
            pending = this::close;
            return;
        }
        ElpisModule m = ModRegistry.get("map_3d");
        if (Keys.pressed(m.s("open").intValue())) pending = this::close;
        if (!ready) {
            ready = true;
            home(m);
            cam.dist = dist * 1.5f;
        }
        int radius = m.s("radius").intValue();
        boolean bar = my > height - 34;
        if (scroll != 0) dist = (float) Math.max(12, Math.min(radius * 80, dist * Math.pow(0.85, scroll)));
        cam.dist += (dist - cam.dist) * Math.min(1, dt * 10);
        if (pressed && !bar) turning = true;
        if (rpressed && !bar) sliding = true;
        if (!down) turning = false;
        if (org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), 1) != org.lwjgl.glfw.GLFW.GLFW_PRESS) sliding = false;
        int dx = mx - lastX, dy = my - lastY;
        lastX = mx;
        lastY = my;
        if (turning && !pressed) {
            cam.yaw += dx * 0.45f;
            cam.pitch = Math.max(8, Math.min(89, cam.pitch + dy * 0.4f));
        } else if (sliding && !rpressed && (dx != 0 || dy != 0)) {
            follow = false;
            double yaw = Math.toRadians(cam.yaw), s = cam.dist * 0.73 / height;
            cam.x += (dx * Math.cos(yaw) - dy * Math.sin(yaw)) * s;
            cam.z += (dx * Math.sin(yaw) + dy * Math.cos(yaw)) * s;
        }
        if (spin && !turning) cam.yaw += dt * 12;
        if (follow) {
            var at = mc.player.getLerpedPos(mc.getRenderTickCounter().getTickProgress(true));
            cam.x = at.x;
            cam.y = at.y + 1;
            cam.z = at.z;
        }

        int left = Map3D.update(mc, radius, 8_000_000L);
        ctx.fillGradient(0, 0, width, height, 0xFF10131C, Ui.mix(0xFF1B1420, Ui.ACCENT, 0.16f));
        Map3D.render(ctx, cam, radius, width, height, mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
        Map3D.overlay(ctx, mc, cam, m, width, height, radius);

        String sub = left > 0 ? "Reading the world... " + left + " chunks left" : radius + " chunks around you";
        float w = Math.max(HudDraw.width("3D Map", 9, true), HudDraw.width(sub, 7, false)) + 20;
        HudDraw.rect(ctx, 8, 8, w, 28, 9, 0xD00B0B0E);
        HudDraw.ring(ctx, 8, 8, w, 28, 9, 0x1CFFFFFF);
        HudDraw.text(ctx, "3D Map", 18, 17, 9, true, Ui.TEXT);
        HudDraw.text(ctx, sub, 18, 28, 7, false, 0xFFC9C9D1);
        bar(ctx, m);
    }

    private void bar(DrawContext ctx, ElpisModule m) {
        String[] labels = {"Radius -", "Radius +", "Center on me", spin ? "Stop turning" : "Turn around", "2D map", "Settings", "Close"};
        int[] ws = {52, 52, 80, 76, 50, 56, 48};
        int total = -4;
        for (int i : ws) total += i + 4;
        int x = (width - total) / 2;
        int y = height - 28;
        HudDraw.rect(ctx, x - 6, y - 5, total + 12, 28, 9, 0xD00B0B0E);
        for (int i = 0; i < labels.length; i++) {
            if (button(ctx, labels[i], x, y, ws[i], 18, i == 4)) act(i, m);
            x += ws[i] + 4;
        }
        Ui.ctext(ctx, "Drag to turn  -  right-click and drag to move  -  scroll to zoom", width / 2, y - 18, 0xD0FFFFFF);
    }

    private void act(int i, ElpisModule m) {
        Setting radius = m.s("radius");
        switch (i) {
            case 0, 1 -> {
                float before = radius.floatValue();
                radius.set(before + (i == 0 ? -1 : 1));
                dist *= (radius.floatValue() * 16 + 8) / (before * 16 + 8);
                ElpisConfig.save();
            }
            case 2 -> home(m);
            case 3 -> spin = !spin;
            case 4 -> pending = () -> mc.setScreen(new MapScreen());
            case 5 -> pending = () -> mc.setScreen(new ModSettingsScreen(null, m));
            default -> pending = this::close;
        }
    }
}