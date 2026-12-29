package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;

/** Affiche les waypoints a l'ecran (marqueur, nom, distance), projetes depuis le monde 3D. */
public final class WaypointRenderer {
    private WaypointRenderer() {}

    public static void render(DrawContext ctx, MinecraftClient mc) {
        ElpisModule mod = ModRegistry.get("waypoints");
        if (mod == null || !mod.enabled) return;
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) return;

        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        Camera cam = mc.gameRenderer.getCamera();
        double yaw = Math.toRadians(cam.getYaw());
        double pitch = Math.toRadians(cam.getPitch());
        Vec3d eye = p.getEyePos();

        // Repere de la camera
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw);
        double ry = 0;
        double rz = -Math.sin(yaw);
        double ux = ry * fz - rz * fy;
        double uy = rz * fx - rx * fz;
        double uz = rx * fy - ry * fx;

        double fov = Math.toRadians(mc.options.getFov().getValue() * Zoom.factor());
        double tanHalf = Math.tan(fov / 2.0);
        double aspect = (double) sw / (double) sh;

        boolean showName = mod.s("names").bool();
        boolean showDist = mod.s("distance").bool();
        boolean arrows = mod.s("arrows").bool();
        int size = mod.s("size").intValue();
        double maxDist = mod.s("max_dist").value;

        for (WaypointManager.Waypoint w : WaypointManager.here(mc)) {
            if (w.hidden) continue;
            double dist = WaypointManager.distance(mc, w);
            if (maxDist > 0 && dist > maxDist) continue;

            double dx = w.x + 0.5 - eye.x;
            double dy = w.y + 1.0 - eye.y;
            double dz = w.z + 0.5 - eye.z;
            double zc = dx * fx + dy * fy + dz * fz;
            double xc = dx * rx + dy * ry + dz * rz;
            double yc = dx * ux + dy * uy + dz * uz;

            boolean behind = zc <= 0.05;
            double sx;
            double sy;
            boolean off = false;
            if (!behind) {
                double nx = xc / (zc * tanHalf * aspect);
                double ny = yc / (zc * tanHalf);
                sx = (nx * 0.5 + 0.5) * sw;
                sy = (0.5 - ny * 0.5) * sh;
                off = sx < 6 || sx > sw - 6 || sy < 6 || sy > sh - 6;
            } else {
                double len = Math.sqrt(xc * xc + yc * yc);
                if (len < 1e-6) {
                    xc = 1;
                    yc = 0;
                    len = 1;
                }
                sx = sw / 2.0 + (xc / len) * sw;
                sy = sh / 2.0 - (yc / len) * sh;
                off = true;
            }

            int color = WaypointManager.colorOf(w);
            if (off) {
                if (!arrows) continue;
                double cx = sw / 2.0;
                double cy = sh / 2.0;
                double vx = sx - cx;
                double vy = sy - cy;
                double mx = cx - 14;
                double my = cy - 14;
                double t = Math.min(mx / Math.max(1e-6, Math.abs(vx)), my / Math.max(1e-6, Math.abs(vy)));
                sx = cx + vx * t;
                sy = cy + vy * t;
                marker(ctx, (int) sx, (int) sy, 3, color);
                if (showDist) Ui.ctext(ctx, WaypointManager.distText(dist), (int) sx, (int) sy + 6, 0xFFFFFFFF);
                continue;
            }

            int x = (int) Math.round(sx);
            int y = (int) Math.round(sy);
            marker(ctx, x, y, size + 2, color);
            int ty = y - size - 16;
            if (showName) {
                String n = w.name == null ? "" : w.name;
                int tw = Ui.tw(n);
                Ui.rrect(ctx, x - tw / 2 - 3, ty - 2, tw + 6, 12, 3, 0x99000000);
                Ui.text(ctx, n, x - tw / 2, ty, 0xFFFFFFFF);
            }
            if (showDist) {
                String d = WaypointManager.distText(dist);
                Ui.ctext(ctx, d, x, y + size + 6, 0xFFE8E8E8);
            }
        }
    }

    /** Petit losange avec contour. */
    static void marker(DrawContext ctx, int cx, int cy, int s, int color) {
        for (int dy = -s - 1; dy <= s + 1; dy++) {
            int half = (s + 1) - Math.abs(dy);
            if (half >= 0) ctx.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, 0xCC000000);
        }
        for (int dy = -s; dy <= s; dy++) {
            int half = s - Math.abs(dy);
            if (half >= 0) ctx.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }
}
