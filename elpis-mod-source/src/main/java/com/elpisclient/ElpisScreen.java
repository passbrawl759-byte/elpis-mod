package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/**
 * Base de tous les ecrans Elpis. Tout est dessine a la main et la souris / le clavier
 * sont lus image par image : pas de widgets Minecraft, donc un rendu identique partout.
 */
public abstract class ElpisScreen extends Screen {
    protected final MinecraftClient mc = MinecraftClient.getInstance();

    protected int mx;
    protected int my;
    protected boolean down;
    protected boolean pressed;
    protected boolean released;
    protected boolean rpressed;
    protected double scroll;
    protected float dt = 0.016f;
    protected float age; // secondes depuis l'ouverture
    protected String tooltip;
    protected Runnable pending;

    private boolean prevDown;
    private boolean prevR;
    private boolean started;
    private long lastNano;

    protected ElpisScreen(String title) {
        super(Text.literal(title));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        mx = mouseX;
        my = mouseY;
        long win = mc.getWindow().getHandle();
        boolean d = GLFW.glfwGetMouseButton(win, 0) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(win, 1) == GLFW.GLFW_PRESS;
        long now = System.nanoTime();
        if (!started) {
            started = true;
            Keys.init(win);
            prevDown = d;
            prevR = r;
            lastNano = now;
        } else {
            Keys.update(win);
        }
        dt = Math.min(0.1f, (now - lastNano) / 1_000_000_000f);
        lastNano = now;
        age += dt;
        pressed = d && !prevDown;
        released = !d && prevDown;
        rpressed = r && !prevR;
        down = d;
        prevDown = d;
        prevR = r;
        tooltip = null;
        pending = null;

        Look.apply();
        Ui.fade = 1f;
        frame(ctx);
        Ui.fade = 1f;

        if (tooltip != null) Ui.tooltip(ctx, tooltip, mx, my, width, height);
        Ui.round = 1f; // le HUD garde ses propres coins
        scroll = 0;
        if (pending != null) pending.run();
    }

    /** Dessine l'ecran et traite les clics de cette image. */
    protected abstract void frame(DrawContext ctx);

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll += vertical;
        return true;
    }

    /** Le paysage, floute derriere les fenetres. En partie, selon le reglage : le paysage ou le jeu. */
    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (!Skin.landscape()) {
            super.renderBackground(ctx, mouseX, mouseY, delta);
            return;
        }
        Look.apply();
        Skin.background(ctx, width, height);
        if (frosted()) {
            ctx.createNewRootLayer(); // le flou ne touche que les couches precedentes
            applyBlur(ctx);
        }
    }

    protected boolean frosted() {
        return true;
    }

    /** Rapproche une valeur de sa cible, plus ou moins vite. */
    protected float to(float value, float target, float speed) {
        if (!Look.anim()) return target;
        value += (target - value) * Math.min(1f, dt * speed);
        return Math.abs(target - value) < 0.004f ? target : value;
    }

    private final Map<String, Float> hovers = new HashMap<>();

    /** Survol progressif, de 0 a 1, memorise par nom. */
    protected float hover(String key, boolean on) {
        float v = to(hovers.getOrDefault(key, 0f), on ? 1f : 0f, 14f);
        hovers.put(key, v);
        return v;
    }

    /** Apparition de 0 a 1, qui demarre a la seconde "from" de cet ecran. */
    protected float appear(float from, float seconds) {
        if (!Look.anim()) return 1f;
        float t = 1f - Math.max(0f, Math.min(1f, (age - from) / seconds));
        return 1f - t * t * t;
    }

    protected void scrollbar(DrawContext ctx, int x, int gy, int gh, int contentH, int maxScroll, float scrollY) {
        if (maxScroll <= 0) return;
        int barH = Math.max(18, gh * gh / contentH);
        Ui.rrect(ctx, x, gy, 3, gh, 99, 0x14FFFFFF);
        Ui.rrect(ctx, x, gy + Math.round((gh - barH) * (scrollY / maxScroll)), 3, barH, 99, Ui.alpha(Ui.ACCENT, 0xD0));
    }

    /** Icone d'un projet, ou sa premiere lettre tant qu'elle n'est pas chargee. */
    protected void icon(DrawContext ctx, String key, net.minecraft.util.Identifier icon, String title, int x, int y, int size) {
        if (icon != null) {
            float shown = hover("icon:" + key, true);
            ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, icon, x, y, 0f, 0f, size, size,
                    Icons.SIZE, Icons.SIZE, Icons.SIZE, Icons.SIZE, Ui.alpha(0xFFFFFFFF, (int) (255 * shown * Ui.fade)));
        } else {
            Ui.rrect(ctx, x, y, size, size, 6, Ui.ACCENT_DARK);
            Ui.ctext(ctx, title.isEmpty() ? "?" : title.substring(0, 1).toUpperCase(), x + size / 2, y + size / 2 - 4, Ui.TEXT);
        }
    }

    /** Cartes vides qui respirent pendant une recherche. */
    protected void skeleton(DrawContext ctx, int x0, int y0, int w, int h, int gap, int cols, int areaH, float open) {
        float pulse = 0.55f + 0.25f * (float) Math.sin(age * 4);
        for (int i = 0; i < cols * (areaH / (h + gap) + 1); i++) {
            int x = x0 + i % cols * (w + gap), y = y0 + i / cols * (h + gap);
            Ui.fade = open * pulse;
            Ui.rrect(ctx, x, y, w, h, 6, Ui.CARD);
            Ui.rrect(ctx, x + 7, y + 7, 30, 30, 6, 0x18FFFFFF);
            Ui.rrect(ctx, x + 44, y + 11, w / 3, 7, 3, 0x18FFFFFF);
            Ui.rrect(ctx, x + 44, y + 25, w / 2, 6, 3, 0x10FFFFFF);
        }
    }

    protected boolean hov(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    protected boolean clicked(int x, int y, int w, int h) {
        return pressed && hov(x, y, w, h);
    }

    /** Vrai pendant qu'une zone de texte ou une touche attend une saisie : Echap ne ferme pas l'ecran. */
    protected boolean blockEsc() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !blockEsc();
    }

    /** Bouton rectangulaire arrondi. Renvoie vrai si on clique dessus. */
    protected boolean button(DrawContext ctx, String label, int x, int y, int w, int h, boolean accent) {
        boolean hover = hov(x, y, w, h);
        float hot = hover(label + x, hover);
        if (accent && hot > 0) Ui.glow(ctx, x, y, w, h, 7, Ui.alpha(Ui.ACCENT, (int) (0x70 * hot)));
        Ui.glass(ctx, x, y, w, h, 5,
                accent ? Ui.mix(Ui.ACCENT, Ui.mix(Ui.ACCENT, Ui.ACCENT_DARK, 0.45f), hot) : Ui.mix(Ui.BTN, Ui.CARD_HOVER, hot),
                accent ? Ui.alpha(Ui.ACCENT_LIGHT, 0x90) : Ui.mix(Ui.BORDER, Ui.BORDER_HOVER, hot));
        Ui.ctext(ctx, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        return pressed && hover;
    }
}
