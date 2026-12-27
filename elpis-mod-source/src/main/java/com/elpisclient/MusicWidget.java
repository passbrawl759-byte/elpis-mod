package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.item.Items;
import org.lwjgl.glfw.GLFW;

/** Lecteur Spotify en jeu : pochette, titre, boutons, avancement et volume. */
final class MusicWidget {
    private static final int W = 164;
    private static final int H = 34;
    private static final int VOLUME_H = 12;
    private static final int GREEN = 0xFF1ED760;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFF9C9CA6;
    private static final int STEP = 5;

    // Position des elements
    private static final float TEXT_X = 36;
    private static final float BUTTON_Y = 26.5f;
    private static final float BAR_X = 78;
    private static final float BAR_W = W - 9 - BAR_X;
    private static final float VOL_X = 21;
    private static final float VOL_W = W - 32 - VOL_X;

    private static ElpisModule mod;
    private static final String[] KEYS = {"open", "play", "next", "prev", "up", "down"};
    private static final boolean[] held = new boolean[KEYS.length];
    private static int heldTicks;

    // Souris
    private static float mx;
    private static float my;
    private static boolean mouse;
    private static boolean mouseDown;
    private static boolean pressed;
    private static String dragging;
    private static float dragValue;
    private static long lastSent;

    private static float open; // ligne du volume : 0 fermee, 1 ouverte
    private static long volumeUntil;
    private static long lastFrame;

    private MusicWidget() {}

    static void register() {
        mod = ModRegistry.hud("spotify", "Spotify", "Control Spotify without leaving the game.", Items.JUKEBOX)
                .tick(MusicWidget::tick).draw(MusicWidget::draw).boxScale()
                .set(Setting.slider("alpha", "Background opacity", 0, 100, 5, 90, "%"),
                        Setting.bool("volume", "Always show volume", false),
                        Setting.bool("hide_paused", "Hide when paused", false),
                        Setting.key("open", "Use the mouse", GLFW.GLFW_KEY_O),
                        Setting.key("play", "Play / pause", GLFW.GLFW_KEY_RIGHT_CONTROL),
                        Setting.key("next", "Next song", GLFW.GLFW_KEY_RIGHT),
                        Setting.key("prev", "Previous song", GLFW.GLFW_KEY_LEFT),
                        Setting.key("up", "Volume up", GLFW.GLFW_KEY_UP),
                        Setting.key("down", "Volume down", GLFW.GLFW_KEY_DOWN))
                .center(21).at(0.5f, 0.012f).on();
    }

    static int openKey() {
        return mod.s("open").intValue();
    }

    // ---------- Touches ----------

    private static void tick(MinecraftClient mc) {
        SpotifyLink.want();
        long win = mc.getWindow().getHandle();
        for (int i = 0; i < KEYS.length; i++) {
            int key = mod.s(KEYS[i]).intValue();
            boolean down = key >= 32 && GLFW.glfwGetKey(win, key) == GLFW.GLFW_PRESS;
            boolean first = down && !held[i];
            held[i] = down;
            if (mc.currentScreen != null) continue;
            if (i >= 4) {
                if (first) heldTicks = 0;
                else if (down) heldTicks++;
                // Un appui : un pas. Touche gardee : un pas tous les 2 ticks
                if (first || down && heldTicks > 7 && heldTicks % 2 == 0) changeVolume(i == 4 ? STEP : -STEP);
            } else if (first) {
                press(mc, i);
            }
        }
    }

    private static void press(MinecraftClient mc, int i) {
        if (i == 0) mc.setScreen(new MusicScreen());
        else if (i == 1) SpotifyLink.toggle();
        else if (i == 2) SpotifyLink.next();
        else SpotifyLink.previous();
    }

    static void changeVolume(int delta) {
        SpotifyLink.Track t = SpotifyLink.track;
        if (t == null || t.volume() < 0) return;
        volumeUntil = System.currentTimeMillis() + 1800;
        SpotifyLink.volume(t.volume() + delta);
    }

    // ---------- Souris ----------

    /** Souris dans le repere du widget. Active dans le chat et avec la touche du lecteur. */
    private static void readMouse(MinecraftClient mc) {
        mouse = mc.currentScreen instanceof ChatScreen || mc.currentScreen instanceof MusicScreen;
        long win = mc.getWindow().getHandle();
        boolean down = GLFW.glfwGetMouseButton(win, 0) == GLFW.GLFW_PRESS;
        pressed = mouse && down && !mouseDown;
        mouseDown = down;
        if (!mouse) {
            dragging = null;
            return;
        }
        double[] x = new double[1];
        double[] y = new double[1];
        int[] w = new int[1];
        int[] h = new int[1];
        GLFW.glfwGetCursorPos(win, x, y);
        GLFW.glfwGetWindowSize(win, w, h);
        float[] r = HudRenderer.rect(mc, mod);
        mx = (float) (x[0] * mc.getWindow().getScaledWidth() / Math.max(1, w[0]) - r[0]) / mod.scale();
        my = (float) (y[0] * mc.getWindow().getScaledHeight() / Math.max(1, h[0]) - r[1]) / mod.scale();
    }

    private static boolean over(float x, float y, float w, float h) {
        return mouse && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static boolean button(DrawContext c, String icon, float cx, float size) {
        boolean hot = dragging == null && over(cx - 6.5f, BUTTON_Y - 5.5f, 13, 11);
        if (hot) HudDraw.rect(c, cx - 5.5f, BUTTON_Y - 5.5f, 11, 11, 5.5f, 0x22FFFFFF);
        HudDraw.icon(c, icon, cx, BUTTON_Y, size, hot ? WHITE : 0xFFDCDCE2);
        return hot && pressed;
    }

    /** Barre a glisser. Renvoie la valeur a afficher, de 0 a 1. */
    private static float slider(DrawContext c, String id, float x, float cy, float w, float value, int color) {
        boolean hot = dragging == null ? over(x - 2, cy - 4, w + 4, 8) : dragging.equals(id);
        if (hot && pressed) dragging = id;
        boolean drag = id.equals(dragging);
        if (drag) {
            value = Math.max(0, Math.min(1, (mx - x) / w));
            dragValue = value;
        }
        HudDraw.rect(c, x, cy - 1, w, 2, 1, 0x33FFFFFF);
        if (value > 0) HudDraw.rect(c, x, cy - 1, Math.max(2, w * value), 2, 1, hot ? GREEN : color);
        if (hot) HudDraw.rect(c, x + w * value - 2.5f, cy - 2.5f, 5, 5, 2.5f, WHITE);
        return value;
    }

    // ---------- Dessin ----------

    private static int[] draw(DrawContext c, MinecraftClient mc, ElpisModule m) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        readMouse(mc);
        SpotifyLink.Track t = SpotifyLink.track;
        boolean menu = mc.currentScreen instanceof ElpisScreen; // editeur, reglages ou lecteur ouvert
        if (t == null) return menu ? empty(c, m) : null;
        if (!t.playing() && m.s("hide_paused").bool() && !menu && !mouse) return null;

        boolean showVolume = t.volume() >= 0 && (mouse || m.s("volume").bool() || now < volumeUntil);
        open += ((showVolume ? 1 : 0) - open) * Math.min(1, dt * 14);
        if (open < 0.01f && !showVolume) open = 0;
        if (open > 0.99f && showVolume) open = 1;
        float h = H + VOLUME_H * open;
        panel(c, m, h);

        // Pochette, ou icone de son si Spotify n'en donne pas
        if (SpotifyLink.cover != null) {
            HudDraw.image(c, SpotifyLink.cover, 4, 4, 26, Icons.SIZE, WHITE);
        } else {
            HudDraw.rect(c, 4, 4, 26, 26, 5, 0xFF2B2B31);
            HudDraw.icon(c, "volume", 17, 17, 11, 0xFFB9B9C2);
        }

        badge(c, W - 17, 5, t.playing(), now);
        float textW = W - 21 - TEXT_X;
        HudDraw.text(c, HudDraw.fit(t.title(), 8, true, textW), TEXT_X, 9, 8, true, WHITE);
        HudDraw.text(c, HudDraw.fit(t.artist(), 6.6f, false, textW), TEXT_X, 17.5f, 6.6f, false, GREY);

        if (button(c, "prev", TEXT_X + 4, 6)) SpotifyLink.previous();
        if (button(c, t.playing() ? "pause" : "play", TEXT_X + 18, 6.6f)) SpotifyLink.toggle();
        if (button(c, "next", TEXT_X + 32, 6)) SpotifyLink.next();

        float done = t.length() <= 0 ? 0 : t.now() / (float) t.length();
        if (t.length() > 0) slider(c, "seek", BAR_X, BUTTON_Y, BAR_W, done, WHITE);

        if (open > 0.6f) volumeRow(c, t, now);
        release(t, now);
        return new int[] {W, Math.round(h)};
    }

    private static void volumeRow(DrawContext c, SpotifyLink.Track t, long now) {
        float y = H + 3.5f;
        float value = slider(c, "volume", VOL_X, y, VOL_W, t.volume() / 100f, WHITE);
        HudDraw.icon(c, value <= 0 ? "mute" : "volume", 12, y, 7.5f, 0xFFC9C9D1);
        String label = Math.round(value * 100) + "%";
        HudDraw.text(c, label, W - 9 - HudDraw.width(label, 6.4f, true), y, 6.4f, true, 0xFFC9C9D1);
        if ("volume".equals(dragging) && now - lastSent > 70 && Math.round(value * 100) != t.volume()) {
            lastSent = now;
            SpotifyLink.volume(Math.round(value * 100));
        }
    }

    /** Fin d'un glissement : la valeur finale part vers Spotify. */
    private static void release(SpotifyLink.Track t, long now) {
        if (dragging == null || mouseDown) return;
        if (dragging.equals("seek")) SpotifyLink.seek((long) (dragValue * t.length()));
        else SpotifyLink.volume(Math.round(dragValue * 100));
        dragging = null;
        lastSent = now;
    }

    private static void panel(DrawContext c, ElpisModule m, float h) {
        HudDraw.rect(c, 0, 0, W, h, 9, Ui.alpha(0x0B0B0E, (int) (m.s("alpha").value * 2.55)));
        HudDraw.ring(c, 0, 0, W, h, 9, 0x1CFFFFFF);
    }

    /** Pastille verte avec un petit egaliseur qui bouge pendant la lecture. */
    private static void badge(DrawContext c, float x, float y, boolean playing, long now) {
        HudDraw.rect(c, x, y, 9, 9, 4.5f, GREEN);
        for (int i = 0; i < 3; i++) {
            float bar = playing ? 2.75f + 1.75f * (float) Math.sin(now / 150.0 + i * 2.1) : 1.5f;
            HudDraw.rect(c, x + 2 + i * 1.75f, y + 4.5f - bar / 2, 1.25f, bar, 0.5f, 0xFF0B0B0E);
        }
    }

    private static int[] empty(DrawContext c, ElpisModule m) {
        panel(c, m, H);
        HudDraw.rect(c, 4, 4, 26, 26, 5, 0xFF2B2B31);
        HudDraw.icon(c, "volume", 17, 17, 11, 0xFFB9B9C2);
        badge(c, W - 17, 5, false, 0);
        String text = !SpotifyLink.WINDOWS ? "Only works on Windows"
                : SpotifyLink.broken ? "Windows blocked it: see spotify.log" : "Open it and play a song";
        HudDraw.text(c, "Spotify", TEXT_X, 12, 8, true, WHITE);
        HudDraw.text(c, HudDraw.fit(text, 6.6f, false, W - 9 - TEXT_X), TEXT_X, 22, 6.6f, false, GREY);
        if (pressed && over(0, 0, W, H)) SpotifyLink.open();
        return new int[] {W, H};
    }
}
