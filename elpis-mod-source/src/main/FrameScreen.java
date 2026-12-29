package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** La fenetre du mod menu : panneau en verre, barre laterale (navigation, presets) et zone de contenu. */
public abstract class FrameScreen extends ElpisScreen {
    protected final Screen parent;

    protected int px;
    protected int py;
    protected int pw;
    protected int ph;
    protected int sideW;
    protected int cx;
    protected int cy;
    protected int cw;
    protected int ch;

    private static long lastFrame;
    private static float navY = -1f;
    private boolean moving;

    private boolean naming;
    private final TextBox presetBox = new TextBox("Preset name...");

    protected FrameScreen(String title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    /** "mods", "waypoints" ou "settings" : l'entree surlignee dans la barre laterale. */
    protected abstract String page();

    protected abstract void content(DrawContext ctx);

    protected boolean contentBlocksEsc() {
        return false;
    }

    protected boolean escapeContent() {
        return false;
    }

    @Override
    protected boolean blockEsc() {
        return naming || contentBlocksEsc();
    }

    @Override
    public void close() {
        mc.setScreen(parent);
    }

    @Override
    protected void frame(DrawContext ctx) {
        // En passant d'une page a l'autre, la fenetre ne bouge pas : seul le contenu arrive
        if (age == 0f) moving = System.nanoTime() - lastFrame > 200_000_000L;
        lastFrame = System.nanoTime();
        float open = moving ? appear(0f, 0.24f) : 1f;

        pw = Math.min(600, width - 16);
        ph = Math.min(340, height - 16);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        sideW = pw < 440 ? 100 : 124;
        cx = px + sideW + 10;
        cy = py + 10;
        cw = pw - sideW - 20;
        ch = ph - 20;

        if (Keys.pressed(GLFW.GLFW_KEY_ESCAPE)) {
            if (naming) naming = false;
            else escapeContent();
        }

        if (Keys.pressed(ElpisConfig.menuKey) && !blockEsc()) {
            pending = this::close;
        }

        // Fond de la fenetre
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0, (1 - open) * 14);
        Ui.fade = open;
        Ui.glow(ctx, px, py, pw, ph, 18, 0x70000000);
        Ui.rrect(ctx, px, py, pw, ph, 9, Ui.PANEL);
        ctx.enableScissor(px, py, px + sideW, py + ph);
        Ui.rrect(ctx, px, py, sideW + 40, ph, 9, Ui.SIDE);
        ctx.disableScissor();
        Ui.fill(ctx, px + sideW, py + 1, px + sideW + 1, py + ph - 1, 0x14FFFFFF);
        Ui.rborder(ctx, px, py, pw, ph, 9, 0x38FFFFFF);

        sidebar(ctx);
        float in = appear(0f, 0.2f);
        ctx.getMatrices().translate(0, (1 - in) * 6);
        Ui.fade = open * in;
        content(ctx);
        ctx.getMatrices().popMatrix();
    }

    private void sidebar(DrawContext ctx) {
        // Logo
        int lh = 36;
        Ui.glow(ctx, px + sideW / 2 - 8, py + 20, 16, 14, 22, Ui.alpha(Ui.ACCENT, 0x38));
        Ui.logo(ctx, px + (sideW - Ui.logoWidth(lh)) / 2, py + 9, lh);

        // Navigation
        int nx = px + 8;
        int nw = sideW - 16;
        int ny = py + 52;
        int hudY = py + ph - 38;
        int setY = hudY - 20;
        int newY = setY - 20;
        // Le cadre de la page active glisse jusqu'a elle
        int[] stops = {ny, ny + 20, ny + 40, setY};
        float goal = stops[List.of("mods", "waypoints", "look", "settings").indexOf(page())] - py;
        navY = navY < 0 || moving && age == 0f ? goal : to(navY, goal, 15f);
        int ay = py + Math.round(navY);
        Ui.glow(ctx, nx, ay, nw, 18, 6, Ui.alpha(Ui.ACCENT, 0x40));
        Ui.rrect(ctx, nx, ay, nw, 18, 5, Ui.alpha(Ui.ACCENT, 0x58));
        Ui.rborder(ctx, nx, ay, nw, 18, 5, Ui.alpha(Ui.ACCENT_LIGHT, 0xB0));
        if (navItem(ctx, "Mods", "mods", nx, ny, nw, page().equals("mods"))) {
            pending = () -> mc.setScreen(new ModsScreen(parent));
        }
        ny += 20;
        if (navItem(ctx, "Waypoints", "pin", nx, ny, nw, page().equals("waypoints"))) {
            pending = () -> mc.setScreen(new WaypointsScreen(parent));
        }
        ny += 20;
        if (navItem(ctx, "Appearance", "look", nx, ny, nw, page().equals("look"))) {
            pending = () -> mc.setScreen(new AppearanceScreen(parent));
        }
        ny += 20;
        if (navItem(ctx, "Wardrobe", "star", nx, ny, nw, false)) {
            pending = () -> mc.setScreen(new WardrobeScreen(this, null));
        }
        ny += 25;

        // Presets
        Ui.text(ctx, "PRESETS", nx + 2, ny, Ui.DIM);
        ny += 12;
        int countY = py + ph - 16;
        List<String> names = PresetManager.names();
        if (names.isEmpty()) {
            if (!naming) {
                String hint = "Save your mods as a preset, then switch in one click.";
                int ty = ny;
                List<String> lines = Ui.wrap(hint, nw - 4);
                if (ty + lines.size() * 10 <= newY) for (String line : lines) {
                    Ui.text(ctx, line, nx + 2, ty, Ui.FAINT);
                    ty += 10;
                }
            }
        } else {
            for (String n : new ArrayList<>(names)) {
                if (ny + 15 > newY - 4) break;
                boolean hover = hov(nx, ny, nw, 15);
                Ui.rrect(ctx, nx, ny, nw, 15, 4, Ui.mix(0x00FFFFFF, 0x18FFFFFF, hover("preset:" + n, hover)));
                Ui.text(ctx, Ui.fit(n, nw - 20), nx + 5, ny + 4, hover ? 0xFFFFFFFF : 0xFFD8CCD1);
                if (hover) {
                    boolean overX = hov(nx + nw - 14, ny, 14, 15);
                    Ui.text(ctx, "x", nx + nw - 10, ny + 4, overX ? Ui.ACCENT_LIGHT : Ui.DIM);
                    if (pressed) {
                        if (overX) PresetManager.delete(n);
                        else PresetManager.apply(n);
                    }
                    tooltip = overX ? "Delete preset" : "Apply preset";
                }
                ny += 17;
            }
        }

        // Boutons du bas
        if (naming) {
            presetBox.focused = true;
            boolean enter = presetBox.update();
            presetBox.draw(ctx, nx, newY, nw, 18);
            if (enter) {
                PresetManager.save(presetBox.text);
                presetBox.text = "";
                naming = false;
            }
            if (pressed && !hov(nx, newY, nw, 18)) naming = false;
        } else {
            presetBox.focused = false;
            if (button(ctx, "+ New preset", nx, newY, nw, 18, true)) {
                naming = true;
                presetBox.text = "";
            }
        }
        if (navItem(ctx, "Settings", "gear", nx, setY, nw, page().equals("settings"))) {
            pending = () -> mc.setScreen(new SettingsScreen(parent));
        }
        if (navItem(ctx, "Edit HUD", "hud", nx, hudY, nw, false)) {
            pending = () -> mc.setScreen(new HudEditorScreen(parent));
        }
        String count = ModRegistry.enabledCount() + " of " + ModRegistry.count(null) + " enabled";
        Ui.ctext(ctx, count, px + sideW / 2, countY, Ui.DIM);
    }

    private boolean navItem(DrawContext ctx, String label, String icon, int x, int y, int w, boolean active) {
        boolean hover = hov(x, y, w, 18);
        float hot = hover("nav:" + label, hover && !active);
        Ui.rrect(ctx, x, y, w, 18, 5, Ui.mix(0x00FFFFFF, 0x16FFFFFF, hot));
        int slide = Math.round(hot * 2);
        Ui.icon(ctx, icon, x + 7 + slide, y + 5, active ? Ui.TEXT : Ui.mix(Ui.DIM, Ui.ACCENT_LIGHT, hot));
        Ui.text(ctx, label, x + 21 + slide, y + 5, active || hover ? Ui.TEXT : Ui.SOFT);
        return pressed && hover && !active;
    }

    protected void scrollbar(DrawContext ctx, int gy, int gh, int contentH, int maxScroll, float scrollY) {
        scrollbar(ctx, cx + cw - 3, gy, gh, contentH, maxScroll, scrollY);
    }
}
