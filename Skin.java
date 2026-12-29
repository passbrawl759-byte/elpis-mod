package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.util.Identifier;

/**
 * Donne le style Elpis aux ecrans de Minecraft. Seul le dessin change : les ecrans, leurs boutons,
 * leurs listes et leurs reglages restent ceux du jeu.
 */
public final class Skin {
    /** Etat d'animation garde par chaque bouton, slider, champ... */
    public static final class Anim {
        float hot;
        float press;
        long seen;
    }

    private static final float OPEN = 0.22f;

    /** Transparence de tout ce qui se dessine pendant l'arrivee d'un ecran. */
    public static float fade = 1f;

    private static Anim current;
    private static long opened;
    private static boolean menus; // ouvert depuis le menu pause ou le menu Elpis
    private static int trackX;
    private static boolean sodium;
    private static float veil;
    private static long veiled;

    private Skin() {}

    public static boolean on() {
        return Look.MOD.s("skin").bool();
    }

    /** Vrai quand le paysage Elpis remplace le fond de Minecraft : jamais dans un monde, ou on voit le jeu. */
    public static boolean landscape() {
        return MinecraftClient.getInstance().world == null && styled();
    }

    /** Vrai quand l'ecran ouvert est un menu au style Elpis, dans un monde ou non. */
    private static boolean styled() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen instanceof HudEditorScreen && mc.world != null) return false;
        if (mc.world == null) return on() || mc.currentScreen instanceof ElpisScreen;
        return on() && menus;
    }

    // ---------- Changement d'ecran ----------

    public static void opening(Screen from, Screen to) {
        if (to == from) return;
        if (to == null) {
            menus = false;
            return;
        }
        if (to instanceof GameMenuScreen || to instanceof ElpisScreen) menus = true;
        else if (from == null) menus = false;
        opened = System.nanoTime();
    }

    /** Le menu principal d'Elpis prend la place de celui du jeu sans qu'on le voie passer. */
    public static Screen swap(Screen s) {
        boolean title = s == null ? MinecraftClient.getInstance().world == null : s.getClass() == TitleScreen.class;
        return title ? new ElpisTitleScreen() : s;
    }

    /** Un onglet change : son contenu arrive en douceur. */
    public static void tab() {
        opened = System.nanoTime() - (long) (OPEN * 0.35e9);
    }

    private static float arrival() {
        if (!Look.anim()) return 1f;
        float t = 1f - Math.max(0f, Math.min(1f, (System.nanoTime() - opened) / 1e9f / OPEN));
        return 1f - t * t * t;
    }

    public static void background(DrawContext ctx, int w, int h) {
        float before = fade;
        fade = 1f;
        Look.landscape(ctx, w, h);
        // Un peu plus sombre derriere les menus que sur le menu principal, pour lire les textes
        long now = System.nanoTime();
        float goal = MinecraftClient.getInstance().currentScreen instanceof ElpisTitleScreen ? 0f : 1f;
        veil = Look.anim() ? veil + (goal - veil) * Math.min(1f, (now - veiled) / 1e9f * 9f) : goal;
        veiled = now;
        ctx.fill(0, 0, w, h, (int) (0x48 * veil) << 24);
        fade = before;
    }

    public static void begin() {
        if (on()) Look.apply();
    }

    public static void beforeContent(DrawContext ctx, Screen s) {
        ctx.getMatrices().pushMatrix();
        sodium = on() && s.getClass().getName().startsWith("net.caffeinemc.mods.sodium.");
        if (s instanceof ElpisScreen || !styled()) return;
        fade = arrival();
        ctx.getMatrices().translate(0, (1 - fade) * 10);
    }

    public static void afterContent(DrawContext ctx) {
        ctx.getMatrices().popMatrix();
        sodium = false;
        fade = 1f;
    }

    public static void end() {
        Ui.round = 1f; // le HUD garde ses propres coins
    }

    /** Sodium remplace les reglages video par son propre ecran : ses couleurs passent a celles du theme. */
    private static int themed(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, a = c >>> 24;
        int max = Math.max(r, Math.max(g, b));
        if (max < 24) return a >= 0xC0 ? Ui.alpha(Ui.mix(Ui.PANEL, Ui.ACCENT, 0.45f), 0xD8) : Ui.alpha(Ui.PANEL, Math.min(0xD0, a + 0x30));
        if (max - Math.min(r, Math.min(g, b)) < 18) return c;
        return Ui.alpha(Ui.mix(0xFF000000, Ui.mix(Ui.ACCENT_LIGHT, 0xFFFFFFFF, 0.25f), max / 255f), a);
    }

    public static int faded(int color) {
        if (sodium && color >>> 24 != 0) color = themed(color);
        return fade >= 1f ? color : Ui.alpha(color, Math.round((color >>> 24) * fade));
    }

    /** Les libelles gris du jeu se lisent mal sur le paysage : un peu plus clairs. */
    public static int label(int color) {
        if (color == 0xFF404040 && on() && MinecraftClient.getInstance().currentScreen instanceof AdvancementsScreen) return faded(Ui.TEXT);
        return faded((color & 0xFFFFFF) == 0xA0A0A0 && styled() ? Ui.alpha(Ui.SOFT, color >>> 24) : color);
    }

    // ---------- Animation des elements ----------

    /** Avant de dessiner un element. Renvoie celui qui etait en cours, a rendre a la fin. */
    public static Anim enter(Anim a, boolean hover) {
        Anim before = current;
        long now = System.nanoTime();
        float dt = a.seen == 0 ? 1f : Math.min(0.1f, (now - a.seen) / 1e9f);
        a.seen = now;
        float goal = hover ? 1f : 0f;
        a.hot = Look.anim() ? a.hot + (goal - a.hot) * Math.min(1f, dt * 14f) : goal;
        a.press = Math.max(0f, a.press - dt * 3.5f);
        current = a;
        return before;
    }

    public static void leave(Anim before) {
        current = before;
    }

    public static void click(Anim a) {
        if (Look.anim()) a.press = 1f;
    }

    // ---------- Dessin ----------

    /** Dessine l'element au style Elpis. Faux : le jeu dessine son image normale. */
    public static boolean sprite(DrawContext ctx, Identifier id, int x, int y, int w, int h, int color) {
        if (!id.getNamespace().equals("minecraft") || !on()) return false;
        String p = id.getPath();
        boolean lit = p.endsWith("_highlighted");
        String kind = lit ? p.substring(0, p.length() - 12) : p;
        float before = Ui.fade;
        Ui.fade = (color >>> 24) / 255f;
        boolean done = draw(ctx, kind, lit, x, y, w, h);
        Ui.fade = before;
        return done;
    }

    private static boolean draw(DrawContext ctx, String kind, boolean lit, int x, int y, int w, int h) {
        float hot = current != null ? current.hot : lit ? 1f : 0f;
        if (kind.startsWith("advancements/tab_")) {
            boolean active = kind.endsWith("_selected");
            Ui.glass(ctx, x + 1, y + 1, w - 2, h - 2, 6, active ? Ui.alpha(Ui.ACCENT, 0xE0) : Ui.PANEL, active ? Ui.ACCENT_LIGHT : 0x40FFFFFF);
            return true;
        }
        switch (kind) {
            case "widget/button", "dialog/warning_button" -> button(ctx, x, y, w, h, hot, lit);
            case "widget/button_disabled", "dialog/warning_button_disabled" -> off(ctx, x, y, w, h);
            case "widget/locked_button", "widget/unlocked_button" -> {
                button(ctx, x, y, w, h, hot, lit);
                lock(ctx, x, y, w, h, kind.equals("widget/locked_button"), Ui.TEXT);
            }
            case "widget/locked_button_disabled", "widget/unlocked_button_disabled" -> {
                off(ctx, x, y, w, h);
                lock(ctx, x, y, w, h, kind.equals("widget/locked_button_disabled"), Ui.FAINT);
            }
            case "widget/cross_button" -> {
                button(ctx, x, y, w, h, hot, lit);
                Ui.bitmap(ctx, x + w / 2 - 3, y + h / 2 - 3, Ui.TEXT, "#...#", ".#.#.", "..#..", ".#.#.", "#...#");
            }
            case "widget/slider" -> {
                trackX = x;
                Ui.rrect(ctx, x, y, w, h, 6, Ui.alpha(Ui.FIELD, 0xC8));
                Ui.rborder(ctx, x, y, w, h, 6, lit ? Ui.ACCENT_LIGHT : Ui.mix(0x40FFFFFF, Ui.alpha(Ui.ACCENT_LIGHT, 0xC0), hot));
            }
            case "widget/slider_handle" -> {
                Ui.rrect(ctx, trackX + 1, y + 1, x + w - trackX - 2, h - 2, 5, Ui.alpha(Ui.ACCENT, (int) (0x78 + 0x38 * hot)));
                if (hot > 0) Ui.glow(ctx, x, y + 2, w, h - 4, 6, Ui.alpha(Ui.ACCENT, (int) (0x90 * hot)));
                Ui.rrect(ctx, x + 2, y + 2, w - 4, h - 4, 3, Ui.mix(Ui.ACCENT, Ui.ACCENT_LIGHT, 0.6f + 0.4f * hot)); // le texte passe devant
            }
            case "widget/checkbox", "widget/checkbox_selected" -> {
                boolean checked = kind.endsWith("selected");
                Ui.rrect(ctx, x, y, w, h, 5, checked ? Ui.ACCENT : Ui.FIELD);
                Ui.rborder(ctx, x, y, w, h, 5, checked || lit ? Ui.ACCENT_LIGHT : Ui.mix(0xA0FFFFFF, Ui.ACCENT_LIGHT, hot));
                if (checked) Ui.bitmap(ctx, x + w / 2 - 4, y + h / 2 - 3, Ui.TEXT, "......##", ".....##.", "##..##..", ".####...", "..##....");
                ring(ctx, x, y, w, h);
            }
            case "widget/text_field" -> {
                Ui.rrect(ctx, x, y, w, h, 5, Ui.alpha(Ui.FIELD, 0xD8));
                Ui.rborder(ctx, x, y, w, h, 5, lit ? Ui.ACCENT : Ui.mix(0x40FFFFFF, 0x80FFFFFF, hot));
            }
            case "widget/scroller_background" -> Ui.rrect(ctx, x + 1, y, 3, h, 99, 0x14FFFFFF);
            case "widget/scroller" -> Ui.rrect(ctx, x + 1, y, 3, h, 99, Ui.alpha(Ui.ACCENT, 0xD0));
            case "widget/tab", "widget/tab_selected" -> {
                boolean active = kind.endsWith("selected");
                if (active) Ui.glow(ctx, x + 2, y + 3, w - 4, h - 5, 6, Ui.alpha(Ui.ACCENT, 0x40));
                Ui.glass(ctx, x + 2, y + 3, w - 4, h - 5, 6, active ? Ui.alpha(Ui.ACCENT, 0xB0) : Ui.mix(Ui.GLASS, Ui.CARD_HOVER, hot),
                        active || lit ? Ui.ACCENT_LIGHT : 0x40FFFFFF);
            }
            case "popup/background" -> {
                float in = arrival();
                float before = fade;
                fade = in;
                ctx.getMatrices().pushMatrix();
                ctx.getMatrices().translate(0, (1 - in) * 10);
                panel(ctx, x, y, w, h);
                ctx.getMatrices().popMatrix();
                fade = before;
            }
            case "social_interactions/background" -> panel(ctx, x, y, w, h);
            case "tooltip/background" -> {
                if (!styled()) return false; // les bulles des objets restent celles du jeu
                Ui.glow(ctx, x + 8, y + 8, w - 16, h - 16, 6, 0x60000000);
                Ui.rrect(ctx, x + 8, y + 8, w - 16, h - 16, 4, Ui.alpha(Ui.BTN, 0xF4));
                Ui.rborder(ctx, x + 8, y + 8, w - 16, h - 16, 4, Ui.BORDER_HOVER);
            }
            case "tooltip/frame" -> {
                return styled();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Les fleches des listes prennent la couleur du theme au survol. */
    public static int tint(Identifier id, int color) {
        String p = id.getPath();
        if (color != -1 || !p.endsWith("_highlighted") || !on()) return color;
        return p.startsWith("server_list/") || p.startsWith("world_list/") || p.startsWith("transferable_list/") ? Ui.ACCENT_LIGHT : color;
    }

    /** Cadre de la page des progres, dessine par-dessus leur arbre. */
    public static boolean frame(DrawContext ctx, Identifier id, int x, int y, int w, int h) {
        if (!id.getPath().equals("textures/gui/advancements/window.png") || !on()) return false;
        int c = 0xFF000000 | Ui.PANEL;
        Ui.rrect(ctx, x, y, w, 12, 5, c);
        ctx.fill(x, y + 6, x + w, y + 18, c);
        ctx.fill(x, y + 18, x + 9, y + h - 9, c);
        ctx.fill(x + w - 9, y + 18, x + w, y + h - 9, c);
        ctx.fill(x, y + h - 9, x + w, y + h - 6, c);
        Ui.rrect(ctx, x, y + h - 12, w, 12, 5, c);
        Ui.rborder(ctx, x, y, w, h, 5, 0x50FFFFFF);
        return true;
    }

    /** Fonds et traits de Minecraft qui n'existent pas dans le style Elpis. */
    public static boolean hidden(Identifier id) {
        if (!id.getNamespace().equals("minecraft") || !on()) return false;
        return switch (id.getPath()) {
            case "textures/gui/header_separator.png", "textures/gui/footer_separator.png",
                 "textures/gui/inworld_header_separator.png", "textures/gui/inworld_footer_separator.png" -> true;
            case "textures/gui/menu_background.png", "textures/gui/inworld_menu_background.png",
                 "textures/gui/tab_header_background.png" -> landscape();
            default -> false;
        };
    }

    private static void button(DrawContext ctx, int x, int y, int w, int h, float hot, boolean lit) {
        if (hot > 0) Ui.glow(ctx, x, y, w, h, 9, Ui.alpha(Ui.ACCENT, (int) (0x80 * hot)));
        Ui.glass(ctx, x, y, w, h, 6, Ui.mix(Ui.GLASS, Ui.alpha(Ui.ACCENT, 0xE0), hot),
                Ui.mix(lit ? Ui.alpha(Ui.ACCENT_LIGHT, 0xB0) : 0x40FFFFFF, Ui.alpha(Ui.ACCENT_LIGHT, 0xE0), hot));
        ring(ctx, x, y, w, h);
    }

    private static void off(DrawContext ctx, int x, int y, int w, int h) {
        Ui.rrect(ctx, x, y, w, h, 6, Ui.alpha(Ui.GLASS, 0x60));
        Ui.rborder(ctx, x, y, w, h, 6, 0x1CFFFFFF);
    }

    /** Clic : un eclat, puis un anneau qui s'ouvre. */
    private static void ring(DrawContext ctx, int x, int y, int w, int h) {
        float t = current == null ? 0f : current.press;
        if (t <= 0f) return;
        int out = Math.round((1 - t) * 4);
        Ui.rrect(ctx, x, y, w, h, 6, Ui.alpha(0xFFFFFFFF, (int) (0x48 * t)));
        Ui.rborder(ctx, x - out, y - out, w + 2 * out, h + 2 * out, 6 + out, Ui.alpha(Ui.ACCENT_LIGHT, (int) (0xE0 * t)));
    }

    private static void lock(DrawContext ctx, int x, int y, int w, int h, boolean closed, int color) {
        Ui.bitmap(ctx, x + w / 2 - 4, y + h / 2 - 5, color, closed ? "..###.." : "...###.", closed ? ".#...#." : "..#...#",
                closed ? ".#...#." : "..#....", "#######", "#######", "###.###", "###.###", "#######", "#######");
    }

    static void panel(DrawContext ctx, int x, int y, int w, int h) {
        Ui.glow(ctx, x, y, w, h, 14, 0x60000000);
        Ui.rrect(ctx, x, y, w, h, 9, Ui.PANEL);
        Ui.rborder(ctx, x, y, w, h, 9, 0x38FFFFFF);
    }

    /** Fenetre en verre derriere une liste, juste autour de ses lignes. */
    public static void list(DrawContext ctx, int left, int top, int right, int bottom) {
        if (right > left && bottom > top) panel(ctx, left, top, right - left, bottom - top);
    }

    public static void bar(DrawContext ctx, int x, int y, int w, int h, float progress) {
        Ui.rrect(ctx, x, y, w, h, 99, Ui.FIELD);
        int done = Math.round(w * Math.max(0f, Math.min(1f, progress)));
        if (done > h) Ui.rrect(ctx, x, y, done, h, 99, Ui.ACCENT);
    }

    public static void row(DrawContext ctx, int x, int y, int w, int h, boolean selected) {
        Ui.rrect(ctx, x, y, w, h, 5, selected ? Ui.alpha(Ui.ACCENT, 0x48) : 0x12FFFFFF);
        if (selected) Ui.rborder(ctx, x, y, w, h, 5, Ui.ACCENT_LIGHT);
    }
}