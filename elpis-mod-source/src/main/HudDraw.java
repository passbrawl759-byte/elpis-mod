package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.text.AttributedString;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Texte lisse (police Inter) et icones, fabriques a la taille exacte des pixels de l'ecran.
 * Les images qui ne servent plus sont rendues apres quelques secondes.
 */
final class HudDraw {
    private static final class Tex {
        Identifier id;
        int w;
        int h;
        long used;
    }

    private interface Painter {
        BufferedImage paint();
    }

    private static final long KEEP = 3000;
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    private static final Map<String, Tex> TEXTURES = new HashMap<>();
    private static final Map<String, Float> WIDTHS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Float> e) {
            return size() > 400;
        }
    };
    /** {normal, gras}, charges en arriere-plan pour ne pas figer le jeu. null si le PC ne sait pas les lire. */
    private static CompletableFuture<Font[]> fonts;
    private static BufferedImage logo;
    private static long cleaned;
    private static int nextId;

    private HudDraw() {}

    static void preload() {
        fonts = CompletableFuture.supplyAsync(() -> {
            try {
                Font[] f = {load("inter_medium"), load("inter_semibold")};
                new TextLayout("Elpis", f[1], FRC); // premiere utilisation : la plus lente
                logo = ImageIO.read(HudDraw.class.getResourceAsStream("/assets/elpis/textures/gui/logo.png"));
                return f;
            } catch (Throwable e) {
                e.printStackTrace();
                return null;
            }
        });
    }

    private static Font load(String name) throws Exception {
        try (InputStream in = HudDraw.class.getResourceAsStream("/assets/elpis/hudfont/" + name + ".ttf")) {
            return Font.createFont(Font.TRUETYPE_FONT, in);
        }
    }

    private static Font[] fonts() {
        return fonts == null ? null : fonts.getNow(null);
    }

    // ---------- Texte ----------

    /** Largeur d'un texte, dans la meme unite que size. */
    static float width(String s, float size, boolean bold) {
        Font[] f = fonts();
        if (f == null) return Ui.tw(s) * size / 9f;
        if (s.isEmpty()) return 0;
        return size * WIDTHS.computeIfAbsent((bold ? "b" : "n") + s, k -> layout(s, f[bold ? 1 : 0].deriveFont(100f)).getAdvance() / 100f);
    }

    /** Raccourcit un texte trop long. */
    static String fit(String s, float size, boolean bold, float max) {
        if (width(s, size, bold) <= max) return s;
        int low = 0;
        int high = s.length();
        while (low < high) {
            int mid = (low + high + 1) / 2;
            if (width(s.substring(0, mid) + "\u2026", size, bold) <= max) low = mid;
            else high = mid - 1;
        }
        if (low > 0 && Character.isHighSurrogate(s.charAt(low - 1))) low--;
        return s.substring(0, low).stripTrailing() + "\u2026";
    }

    /** Ecrit un texte centre verticalement sur cy. */
    static void text(DrawContext c, String s, float x, float cy, float size, boolean bold, int color) {
        if (s.isBlank()) return;
        Font[] f = fonts();
        if (f == null) { // police pas encore prete : celle du jeu
            Matrix3x2fStack m = c.getMatrices();
            m.pushMatrix();
            m.translate(x, cy - size * 0.45f);
            m.scale(size / 9f, size / 9f);
            Ui.text(c, s, 0, 0, color);
            m.popMatrix();
            return;
        }
        int px = pixels(c, size);
        Tex t = texture("t" + (bold ? "b" : "n") + px + s, () -> {
            TextLayout l = layout(s, f[bold ? 1 : 0].deriveFont((float) px));
            int w = (int) Math.ceil(Math.max(l.getAdvance(), l.getBounds().getMaxX())) + 2;
            BufferedImage img = new BufferedImage(Math.max(1, w), Math.max(1, Math.round(px * 1.5f)), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = graphics(img);
            l.draw(g, 0, Math.round(px * 1.1f));
            g.dispose();
            return img;
        });
        // Les majuscules d'Inter font 0,727 de la taille : c'est leur milieu qu'on aligne
        blit(c, t, x, cy, 0, Math.round(px * 0.3635f) - Math.round(px * 1.1f), color);
    }

    /** Les caracteres absents d'Inter (japonais, coreen, arabe...) prennent une police du PC. */
    private static TextLayout layout(String s, Font font) {
        if (font.canDisplayUpTo(s) < 0) return new TextLayout(s, font, FRC);
        AttributedString a = new AttributedString(s);
        a.addAttribute(TextAttribute.FONT, font);
        Font other = new Font(Font.SANS_SERIF, Font.PLAIN, 1).deriveFont(font.getSize2D());
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            int end = i + Character.charCount(cp);
            if (!font.canDisplay(cp)) a.addAttribute(TextAttribute.FONT, other, i, end);
            i = end;
        }
        return new TextLayout(a.getIterator(), FRC);
    }

    // ---------- Formes ----------

    /** Rectangle arrondi place au quart de pixel d'interface. */
    static void rect(DrawContext c, float x, float y, float w, float h, float r, int color) {
        box(c, x, y, w, h, r, color, false);
    }

    static void ring(DrawContext c, float x, float y, float w, float h, float r, int color) {
        box(c, x, y, w, h, r, color, true);
    }

    private static void box(DrawContext c, float x, float y, float w, float h, float r, int color, boolean ring) {
        c.getMatrices().pushMatrix();
        c.getMatrices().scale(0.25f, 0.25f);
        int ix = Math.round(x * 4), iy = Math.round(y * 4), iw = Math.round(w * 4), ih = Math.round(h * 4), ir = Math.round(r * 4);
        if (ring) Ui.rborder(c, ix, iy, iw, ih, ir, color);
        else Ui.rrect(c, ix, iy, iw, ih, ir, color);
        c.getMatrices().popMatrix();
    }

    /** Image carree deja chargee. */
    static void image(DrawContext c, Identifier id, float x, float y, float size, int source, int color) {
        Matrix3x2fStack m = c.getMatrices();
        float g = Ui.scale();
        float s = m.m00 * g;
        int x0 = Math.round(x * s + m.m20 * g);
        int y0 = Math.round(y * s + m.m21 * g);
        int px = Math.round(size * s);
        m.pushMatrix();
        m.identity().scale(1f / g);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x0, y0, 0f, 0f, px, px, source, source, source, source, Ui.faded(color));
        m.popMatrix();
    }

    /** Logo d'Elpis, haut de h, centre verticalement sur cy. */
    static void logo(DrawContext c, float x, float cy, float h) {
        if (fonts() == null || logo == null) return;
        int px = pixels(c, h);
        Tex t = texture("logo" + px, () -> {
            BufferedImage src = logo;
            int w = Math.max(1, Math.round(px * (float) Ui.LOGO_W / Ui.LOGO_H));
            while (src.getHeight() >= px * 2) src = resize(src, src.getWidth() / 2, src.getHeight() / 2);
            return resize(src, w, px);
        });
        blit(c, t, x, cy, 0, -px / 2, 0xFFFFFFFF);
    }

    private static BufferedImage resize(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    // ---------- Icones (dessinees sur une grille de 24) ----------

    static void icon(DrawContext c, String kind, float cx, float cy, float size, int color) {
        int px = pixels(c, size);
        Tex t = texture("i" + kind + px, () -> {
            BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = graphics(img);
            g.scale(px / 24.0, px / 24.0);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            paint(g, kind);
            g.dispose();
            return img;
        });
        blit(c, t, cx, cy, -px / 2, -px / 2, color);
    }

    private static void paint(Graphics2D g, String kind) {
        switch (kind) {
            case "fps": // compteur de vitesse
                g.draw(new Arc2D.Double(2.5, 4, 19, 19, -30, 240, Arc2D.OPEN));
                g.draw(line(12, 14, 16, 9.5));
                break;
            case "ping":
                for (int i = 0; i < 4; i++) g.fill(new RoundRectangle2D.Double(2 + i * 5.3, 16 - i * 4.4, 3.8, 5 + i * 4.4, 1.6, 1.6));
                break;
            case "speed": // deux empreintes de pas
                foot(g, 7, 9.5);
                foot(g, 17, 14.5);
                break;
            case "clock":
                g.draw(new Ellipse2D.Double(2.5, 2.5, 19, 19));
                g.draw(line(12, 6.8, 12, 12.2, 15.6, 14.4));
                break;
            case "play":
                g.fill(triangle(6, 3.2, 20.5, 12, 6, 20.8));
                g.draw(triangle(6, 3.2, 20.5, 12, 6, 20.8));
                break;
            case "pause":
                g.fill(new RoundRectangle2D.Double(4.5, 2.5, 5.4, 19, 2.4, 2.4));
                g.fill(new RoundRectangle2D.Double(14.1, 2.5, 5.4, 19, 2.4, 2.4));
                break;
            case "next":
                g.fill(triangle(3.5, 4, 16.5, 12, 3.5, 20));
                g.draw(triangle(3.5, 4, 16.5, 12, 3.5, 20));
                g.fill(new RoundRectangle2D.Double(18.6, 2.9, 3, 18.2, 1.6, 1.6));
                break;
            case "prev":
                g.transform(new AffineTransform(-1, 0, 0, 1, 24, 0));
                paint(g, "next");
                break;
            case "mute":
                speaker(g);
                g.draw(line(16.4, 9.2, 21.8, 14.8));
                g.draw(line(21.8, 9.2, 16.4, 14.8));
                break;
            case "volume":
                speaker(g);
                g.draw(new Arc2D.Double(10.5, 8, 8, 8, -48, 96, Arc2D.OPEN));
                g.draw(new Arc2D.Double(6.5, 4, 16, 16, -48, 96, Arc2D.OPEN));
                break;
            default:
                break;
        }
    }

    private static void speaker(Graphics2D g) {
        Path2D p = new Path2D.Double();
        p.moveTo(2.4, 9);
        p.lineTo(6.2, 9);
        p.lineTo(11.4, 4.4);
        p.lineTo(11.4, 19.6);
        p.lineTo(6.2, 15);
        p.lineTo(2.4, 15);
        p.closePath();
        g.draw(p);
    }

    private static void foot(Graphics2D g, double x, double y) {
        g.fill(new Ellipse2D.Double(x - 3.6, y - 7.5, 7.2, 10.4));
        g.fill(new RoundRectangle2D.Double(x - 2.8, y + 4, 5.6, 4, 3, 3));
    }

    private static Path2D line(double... p) {
        Path2D path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        return path;
    }

    private static Path2D triangle(double... p) {
        Path2D path = line(p);
        path.closePath();
        return path;
    }

    // ---------- Textures ----------

    private static Graphics2D graphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    /** Taille en vrais pixels de l'ecran. */
    private static int pixels(DrawContext c, float size) {
        return Math.max(1, Math.round(size * c.getMatrices().m00 * Ui.scale()));
    }

    private static Tex texture(String key, Painter painter) {
        long now = System.currentTimeMillis();
        clean(now);
        Tex t = TEXTURES.computeIfAbsent(key, k -> {
            BufferedImage img = painter.paint();
            Tex n = new Tex();
            n.w = img.getWidth();
            n.h = img.getHeight();
            NativeImage out = new NativeImage(n.w, n.h, false);
            for (int y = 0; y < n.h; y++) {
                for (int x = 0; x < n.w; x++) out.setColorArgb(x, y, img.getRGB(x, y));
            }
            n.id = Identifier.of("elpis", "hud/" + nextId++);
            MinecraftClient.getInstance().getTextureManager().registerTexture(n.id, new NativeImageBackedTexture(() -> "elpis hud", out));
            return n;
        });
        t.used = now;
        return t;
    }

    /** Une image inutilisee depuis KEEP ms n'est dans aucune image en cours de rendu : on peut la detruire. */
    private static void clean(long now) {
        if (now - cleaned < 1000) return;
        cleaned = now;
        TEXTURES.values().removeIf(t -> {
            if (now - t.used < KEEP) return false;
            MinecraftClient.getInstance().getTextureManager().destroyTexture(t.id);
            return true;
        });
    }

    /** Pose une texture pixel pour pixel. dx et dy sont en vrais pixels. */
    private static void blit(DrawContext c, Tex t, float x, float y, int dx, int dy, int color) {
        Matrix3x2fStack m = c.getMatrices();
        float g = Ui.scale();
        float s = m.m00 * g;
        int x0 = Math.round(x * s + m.m20 * g) + dx;
        int y0 = Math.round(y * s + m.m21 * g) + dy;
        m.pushMatrix();
        m.identity().scale(1f / g);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, t.id, x0, y0, 0f, 0f, t.w, t.h, t.w, t.h, t.w, t.h, Ui.faded(color));
        m.popMatrix();
    }
}
