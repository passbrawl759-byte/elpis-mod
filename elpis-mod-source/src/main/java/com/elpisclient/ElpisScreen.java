package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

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
        pressed = d && !prevDown;
        released = !d && prevDown;
        rpressed = r && !prevR;
        down = d;
        prevDown = d;
        prevR = r;
        tooltip = null;
        pending = null;

        frame(ctx);

        if (tooltip != null) Ui.tooltip(ctx, tooltip, mx, my, width, height);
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

    /** Fond flou du jeu (en partie) ou degrade (depuis le menu principal). */
        protected void background(DrawContext ctx, float delta) {
        if (mc.world == null) {
            landscape(ctx);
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
        int bg = accent ? (hover ? Ui.ACCENT_LIGHT : Ui.ACCENT) : (hover ? Ui.CARD_HOVER : 0xFF140A0E);
        Ui.rrect(ctx, x, y, w, h, 4, bg);
        if (!accent) Ui.rborder(ctx, x, y, w, h, 4, hover ? Ui.BORDER_HOVER : Ui.BORDER);
        Ui.ctext(ctx, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        return pressed && hover;
    }

    private static final net.minecraft.util.Identifier BG =
            net.minecraft.util.Identifier.of("elpis", "textures/gui/title_bg.png");

    /** Paysage avec zoom lent, voile sombre et petales. */
    void landscape(DrawContext ctx) {
        double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
        float zoom = 1.08f + 0.06f * (float) Math.sin(t * 0.12);
        float scale = Math.max(width / 1308f, height / 736f) * zoom;
        float slide = (float) Math.sin(t * 0.07) * width * 0.015f;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate((width - 1308 * scale) / 2f + slide, (height - 736 * scale) / 2f);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, BG,
                0, 0, 0f, 0f, 1308, 736, 1308, 736);
        ctx.getMatrices().popMatrix();

        ctx.fillGradient(0, 0, width, height, 0x35000000, 0x90100508);

        int[] colors = {0xD0F4B6E8, 0xD0C79BF2, 0xD0FFFFFF};
        for (int i = 0; i < 36; i++) {
            double speed = 9 + (i * 7) % 13;
            int y = (int) ((i * 53 + t * speed) % (height + 10)) - 5;
            int x = (int) ((i * 97 + t * speed * 0.6 + Math.sin(t + i) * 8) % (width + 10)) - 5;
            int size = 1 + i % 2;
            ctx.fill(x, y, x + size + 1, y + size, colors[i % 3]);
        }
    }

}
