package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Editeur de HUD : glisse chaque widget ou tu veux, redimensionne avec la poignee ou la molette,
 * clic droit pour ouvrir les reglages du mod.
 */
public class HudEditorScreen extends ElpisScreen {
    private static boolean align = true;

    private final Screen parent;
    private ElpisModule dragMod;
    private float dragOffX;
    private float dragOffY;
    private ElpisModule resizeMod;
    private int resizeStartX;
    private float resizeStartScale;
    private ElpisModule selected;
    private boolean changed;

    // Lignes de guidage affichees pendant le deplacement
    private int guideX = -1;
    private int guideY = -1;

    public HudEditorScreen(Screen parent) {
        super("Edit HUD");
        this.parent = parent;
    }

    @Override
    public void close() {
        if (changed) ElpisConfig.save();
        mc.setScreen(parent);
    }

    private List<ElpisModule> widgets() {
        List<ElpisModule> out = new ArrayList<>();
        for (ElpisModule m : ModRegistry.ALL) {
            if (m.enabled && m.isHud()) out.add(m);
        }
        return out;
    }

    @Override
    protected void frame(DrawContext ctx) {
        if (mc.world != null) {
            ctx.fill(0, 0, width, height, 0x66000000);
        } else {
            ctx.fillGradient(0, 0, width, height, 0xFF1B0A10, 0xFF330A1C);
        }

        if (Keys.pressed(ElpisConfig.menuKey)) {
            pending = this::close;
        }

        List<ElpisModule> list = widgets();

        // Widgets
        for (ElpisModule m : list) {
            HudRenderer.drawModule(ctx, mc, m, true);
        }

        // Zone centrale : logo + boutons
        int cxm = width / 2;
        int logoH = 44;
        int top = height / 2 - 60;
        Ui.logo(ctx, cxm - Ui.logoWidth(logoH) / 2, top, logoH);
        int bw = 120;
        int by = top + logoH + 10;
        boolean onUi = false;
        if (hov(cxm - bw / 2, by, bw, 36)) onUi = true;
        if (button(ctx, "MODS", cxm - bw / 2, by, bw, 16, true)) {
            pending = () -> mc.setScreen(new ModsScreen(parent));
        }
        if (button(ctx, "ALIGN: " + (align ? "ON" : "OFF"), cxm - bw / 2, by + 20, bw, 16, false)) {
            align = !align;
        }
        if (button(ctx, "RESET ALL", cxm - bw / 2, by + 40, bw, 16, false)) {
            for (ElpisModule m : list) m.resetPosition();
            ElpisConfig.save();
        }
        if (hov(cxm - bw / 2, by, bw, 56)) onUi = true;

        // Aide
        String hint = "Drag to move  -  corner handle or scroll to resize  -  right-click for settings";
        int hw = Ui.tw(hint) + 12;
        Ui.rrect(ctx, cxm - hw / 2, height - 18, hw, 14, 4, 0xB0100A0D);
        Ui.ctext(ctx, hint, cxm, height - 15, 0xFFC9BCC2);
        if (list.isEmpty()) {
            Ui.ctext(ctx, "No HUD mod is enabled. Turn some on in the Mods menu.", cxm, by + 66, Ui.DIM);
        }

        // Contours des widgets
        ElpisModule hovered = null;
        for (int i = list.size() - 1; i >= 0; i--) {
            ElpisModule m = list.get(i);
            float[] r = HudRenderer.rect(mc, m);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                hovered = m;
                break;
            }
        }
        for (ElpisModule m : list) {
            float[] r = HudRenderer.rect(mc, m);
            int x = Math.round(r[0]);
            int y = Math.round(r[1]);
            int w = Math.round(r[2]);
            int h = Math.round(r[3]);
            boolean active = m == dragMod || m == resizeMod;
            boolean hot = m == hovered || m == selected || active;
            Ui.rrect(ctx, x - 2, y - 2, w + 4, h + 4, 4, hot ? Ui.alpha(Ui.ACCENT, 0x28) : 0x14FFFFFF);
            Ui.rborder(ctx, x - 2, y - 2, w + 4, h + 4, 4, hot ? Ui.ACCENT : 0x55FFFFFF);
            // Poignee de redimensionnement
            ctx.fill(x + w - 4, y + h - 4, x + w + 2, y + h + 2, hot ? Ui.ACCENT : 0x88FFFFFF);
            if (m == hovered || m == dragMod || m == resizeMod) {
                String label = m.name + "  " + Math.round(m.scale() * 100) + "%";
                int lw = Ui.tw(label) + 8;
                int lx = Math.max(2, Math.min(x, width - lw - 2));
                int ly = y - 15 < 2 ? y + h + 5 : y - 15;
                Ui.rrect(ctx, lx, ly, lw, 12, 3, 0xE0140C10);
                Ui.text(ctx, label, lx + 4, ly + 2, 0xFFFFFFFF);
            }
        }

        // Guides d'alignement
        if (dragMod != null && align) {
            if (guideX >= 0) ctx.fill(guideX, 0, guideX + 1, height, Ui.alpha(Ui.ACCENT_LIGHT, 0xA0));
            if (guideY >= 0) ctx.fill(0, guideY, width, guideY + 1, Ui.alpha(Ui.ACCENT_LIGHT, 0xA0));
        }

        // Debut d'une action
        if (pressed && !onUi && hovered != null) {
            float[] r = HudRenderer.rect(mc, hovered);
            boolean onHandle = mx >= r[0] + r[2] - 6 && my >= r[1] + r[3] - 6;
            selected = hovered;
            if (onHandle) {
                resizeMod = hovered;
                resizeStartX = mx;
                resizeStartScale = hovered.scale();
            } else {
                dragMod = hovered;
                dragOffX = mx - r[0];
                dragOffY = my - r[1];
            }
        }
        if (rpressed && !onUi && hovered != null) {
            ElpisModule m = hovered;
            if (changed) ElpisConfig.save();
            pending = () -> mc.setScreen(new ModSettingsScreen(parent, m));
        }

        // Deplacement
        if (dragMod != null) {
            if (down) {
                move(dragMod, list);
            } else {
                dragMod = null;
                guideX = -1;
                guideY = -1;
                ElpisConfig.save();
                changed = false;
            }
        }
        // Redimensionnement a la poignee
        if (resizeMod != null) {
            if (down) {
                float s = resizeStartScale + (mx - resizeStartX) * 0.012f;
                setScale(resizeMod, s);
            } else {
                resizeMod = null;
                ElpisConfig.save();
                changed = false;
            }
        }
        // Molette
        if (scroll != 0 && hovered != null && dragMod == null && resizeMod == null) {
            setScale(hovered, hovered.scale() + (float) scroll * 0.1f);
            ElpisConfig.save();
        }
    }

    private void setScale(ElpisModule m, float scale) {
        if (!m.has("scale")) return;
        Setting s = m.s("scale");
        s.set(Math.max(0.5f, Math.min(3f, scale)) * 100.0);
        changed = true;
    }

    private void move(ElpisModule m, List<ElpisModule> list) {
        int sw = width;
        int sh = height;
        float[] r = HudRenderer.rect(mc, m);
        float w = r[2];
        float h = r[3];
        float x = mx - dragOffX;
        float y = my - dragOffY;
        guideX = -1;
        guideY = -1;

        if (align) {
            int snap = 4;
            List<Float> xs = new ArrayList<>();
            List<Float> ys = new ArrayList<>();
            xs.add(0f);
            xs.add(sw / 2f);
            xs.add((float) sw);
            ys.add(0f);
            ys.add(sh / 2f);
            ys.add((float) sh);
            for (ElpisModule o : list) {
                if (o == m) continue;
                float[] q = HudRenderer.rect(mc, o);
                xs.add(q[0]);
                xs.add(q[0] + q[2]);
                xs.add(q[0] + q[2] / 2f);
                ys.add(q[1]);
                ys.add(q[1] + q[3]);
                ys.add(q[1] + q[3] / 2f);
            }
            float bestDx = snap + 1;
            for (float line : xs) {
                float[] cand = {line - x, line - (x + w), line - (x + w / 2f)};
                for (float c : cand) {
                    if (Math.abs(c) < Math.abs(bestDx)) {
                        bestDx = c;
                        guideX = Math.round(line);
                    }
                }
            }
            float bestDy = snap + 1;
            for (float line : ys) {
                float[] cand = {line - y, line - (y + h), line - (y + h / 2f)};
                for (float c : cand) {
                    if (Math.abs(c) < Math.abs(bestDy)) {
                        bestDy = c;
                        guideY = Math.round(line);
                    }
                }
            }
            if (Math.abs(bestDx) <= snap) x += bestDx;
            else guideX = -1;
            if (Math.abs(bestDy) <= snap) y += bestDy;
            else guideY = -1;
            if (guideX >= sw) guideX = sw - 1;
            if (guideY >= sh) guideY = sh - 1;
        }

        x = Math.max(0, Math.min(sw - w, x));
        y = Math.max(0, Math.min(sh - h, y));
        m.hx = x / sw;
        m.hy = y / sh;
        changed = true;
    }
}
