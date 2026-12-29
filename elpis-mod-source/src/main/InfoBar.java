package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.item.Items;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Barre du haut : logo, FPS, ping, vitesse et heure dans une seule pilule. */
final class InfoBar {
    private static final int H = 18;
    private static final float SIZE = 7.4f;
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");

    private static double lastX;
    private static double lastZ;
    private static double walked;
    private static int ticks;
    private static double speed;

    private InfoBar() {}

    static void register() {
        ModRegistry.hud("info_bar", "Elpis Bar", "FPS, ping, speed and time in one bar.", Items.NETHER_STAR)
                .tick(InfoBar::tick).draw(InfoBar::draw).boxScale()
                .set(Setting.slider("alpha", "Background opacity", 0, 100, 5, 90, "%"),
                        Setting.bool("name", "Show the Elpis name", true),
                        Setting.bool("fps", "Show FPS", true),
                        Setting.bool("ping", "Show ping", true),
                        Setting.bool("speed", "Show speed", true),
                        Setting.bool("time", "Show time", true),
                        Setting.choice("clock", "Time", 0, "Real time", "Time played"))
                .center(0).at(0.5f, 0.012f).on();
    }

    /** Vraie vitesse : la distance parcourue sur 5 ticks. */
    private static void tick(MinecraftClient mc) {
        double x = mc.player.getX();
        double z = mc.player.getZ();
        double d = Math.hypot(x - lastX, z - lastZ);
        lastX = x;
        lastZ = z;
        if (d < 10) walked += d; // plus loin en un tick : une teleportation
        if (++ticks % 5 == 0) {
            speed = walked * 4;
            walked = 0;
        }
    }

    private static int ping(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null) return 0;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? 0 : e.getLatency();
    }

    private static String time(ElpisModule m) {
        if (m.s("clock").intValue() == 0) return LocalTime.now().format(HOUR);
        long min = (System.currentTimeMillis() - ModRegistry.START) / 60000;
        return String.format(Locale.ROOT, "%02d:%02d", min / 60, min % 60);
    }

    private static int[] draw(DrawContext c, MinecraftClient mc, ElpisModule m) {
        // {icone, texte, texte le plus large attendu} : la barre ne change pas de taille a chaque chiffre
        String[][] parts = {
            m.s("fps").bool() ? new String[] {"fps", mc.getCurrentFps() + " fps", "000 fps"} : null,
            m.s("ping").bool() ? new String[] {"ping", ping(mc) + " ms", "00 ms"} : null,
            m.s("speed").bool() ? new String[] {"speed", String.format(Locale.ROOT, "%.1f b/s", speed), "0.0 b/s"} : null,
            m.s("time").bool() ? new String[] {"clock", time(m), "00:00"} : null
        };
        boolean name = m.s("name").bool();
        float logoW = 11.5f * Ui.LOGO_W / Ui.LOGO_H;
        float w = 9 + logoW + (name ? 4.5f + HudDraw.width("Elpis", 8.2f, true) : 0);
        for (String[] p : parts) {
            if (p != null) w += 24.5f + slot(p);
        }
        w = (float) Math.ceil(w + 9);

        HudDraw.rect(c, 0, 0, w, H, 9, Ui.alpha(0x0B0B0E, (int) (m.s("alpha").value * 2.55)));
        HudDraw.ring(c, 0, 0, w, H, 9, 0x1CFFFFFF);
        float mid = H / 2f;
        float x = 9;
        HudDraw.logo(c, x, mid, 11.5f);
        x += logoW;
        if (name) {
            HudDraw.text(c, "Elpis", x + 4.5f, mid, 8.2f, true, 0xFFFFFFFF);
            x += 4.5f + HudDraw.width("Elpis", 8.2f, true);
        }
        for (String[] p : parts) {
            if (p == null) continue;
            HudDraw.rect(c, x + 6.5f, mid - 4, 0.5f, 8, 0, 0x30FFFFFF);
            HudDraw.icon(c, p[0], x + 17, mid, 7.5f, 0xFFD6D6DC);
            HudDraw.text(c, p[1], x + 24.5f, mid, SIZE, true, 0xFFF2F2F5);
            x += 24.5f + slot(p);
        }
        return new int[] {(int) w, H};
    }

    private static float slot(String[] p) {
        return Math.max(HudDraw.width(p[1], SIZE, true), HudDraw.width(p[2], SIZE, true));
    }
}
