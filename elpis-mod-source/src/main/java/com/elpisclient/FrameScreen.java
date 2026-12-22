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
        background(ctx, dt);

        pw = Math.min(560, width - 16);
        ph = Math.min(330, height - 16);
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
        Ui.rrect(ctx, px, py, pw, ph, 8, Ui.PANEL);
        Ui.rrect(ctx, px, py, sideW, ph, 8, Ui.SIDE);
        ctx.fill(px + sideW - 8, py, px + sideW, py + ph, Ui.SIDE);
        ctx.fill(px + sideW, py + 1, px + sideW + 1, py + ph - 1, 0x1FFFFFFF);
        Ui.rborder(ctx, px, py, pw, ph, 8, 0x40FFFFFF);

        sidebar(ctx);
        content(ctx);
    }

    private void sidebar(DrawContext ctx) {
        // Logo
        int lh = 36;
        Ui.logo(ctx, px + (sideW - Ui.logoWidth(lh)) / 2, py + 9, lh);

        // Navigation
        int nx = px + 8;
        int nw = sideW - 16;
        int ny = py + 54;
        if (navItem(ctx, "Mods", "mods", nx, ny, nw, page().equals("mods"))) {
            pending = () -> mc.setScreen(new ModsScreen(parent));
        }
        ny += 21;
        if (navItem(ctx, "Waypoints", "pin", nx, ny, nw, page().equals("waypoints"))) {
            pending = () -> mc.setScreen(new WaypointsScreen(parent));
        }
        ny += 25;

        // Presets
        Ui.text(ctx, "PRESETS", nx + 2, ny, Ui.DIM);
        ny += 12;
        int bottom = py + ph - 8;
        int countY = bottom - 8;
        int hudY = countY - 22;
        int setY = hudY - 20;
        int newY = setY - 20;
        List<String> names = PresetManager.names();
        if (names.isEmpty()) {
            if (!naming) {
                String hint = "Save your current mod setup as a preset and switch between play styles in one click.";
                int ty = ny;
                for (String line : wrap(hint, nw - 4)) {
                    if (ty + 9 > newY - 4) break;
                    Ui.text(ctx, line, nx + 2, ty, 0xFF6F6168);
                    ty += 10;
                }
            }
        } else {
            for (String n : new ArrayList<>(names)) {
                if (ny + 15 > newY - 4) break;
                boolean hover = hov(nx, ny, nw, 15);
                if (hover) Ui.rrect(ctx, nx, ny, nw, 15, 4, 0xFF1A0E13);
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
        if (active) {
            Ui.rrect(ctx, x, y, w, 18, 4, Ui.alpha(Ui.ACCENT, 0x40));
            Ui.rborder(ctx, x, y, w, 18, 4, Ui.alpha(Ui.ACCENT, 0xA0));
        } else {
            Ui.rrect(ctx, x, y, w, 18, 4, hover ? Ui.CARD_HOVER : 0xFF140A0E);
            Ui.rborder(ctx, x, y, w, 18, 4, hover ? Ui.BORDER_HOVER : 0x20FFFFFF);
        }
        int col = active ? 0xFFFFFFFF : (hover ? 0xFFFFFFFF : 0xFFD8CCD1);
        Ui.icon(ctx, icon.equals("mods") ? "mods" : icon, x + 7, y + 5, active ? Ui.ACCENT_LIGHT : Ui.DIM);
        Ui.text(ctx, label, x + 21, y + 5, col);
        return pressed && hover && !active;
    }

    private List<String> wrap(String s, int maxW) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            String t = cur.length() == 0 ? word : cur + " " + word;
            if (Ui.tw(t) > maxW && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(t);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }
}
