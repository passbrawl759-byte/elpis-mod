package com.elpisclient;

import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Vraies icones des projets Modrinth : telechargees en arriere-plan, reduites et arrondies. */
final class Icons {
    static final int SIZE = 96;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "elpis-icons");
        t.setDaemon(true);
        return t;
    });
    private static final Map<String, Identifier> READY = new HashMap<>();
    private static final Set<String> ASKED = new HashSet<>();
    private static int session;
    private static int next;

    private Icons() {}

    /** L'icone si elle est prete, sinon null (et le telechargement demarre). Fil du jeu seulement. */
    static Identifier get(String url) {
        return url.startsWith("https://cdn.modrinth.com/") ? local(url, () -> AddModsScreen.fetch(url, null)) : null;
    }

    /** Meme chose pour une image lue ailleurs, par exemple dans un pack installe. */
    static Identifier local(String url, Callable<byte[]> source) {
        Identifier id = READY.get(url);
        if (id != null || !ASKED.add(url)) return id;
        int mine = session;
        POOL.execute(() -> {
            try {
                int[] argb = decode(source.call());
                MinecraftClient mc = MinecraftClient.getInstance();
                mc.execute(() -> {
                    if (mine != session) return;
                    NativeImage img = new NativeImage(SIZE, SIZE, false);
                    for (int i = 0; i < argb.length; i++) img.setColorArgb(i % SIZE, i / SIZE, argb[i]);
                    Identifier tex = Identifier.of("elpis", "icon/" + next++);
                    mc.getTextureManager().registerTexture(tex, new Look.Smooth(img));
                    READY.put(url, tex);
                });
            } catch (Exception | LinkageError e) {
                // Icone illisible : la lettre du mod reste affichee
            }
        });
        return null;
    }

    /** Rend la memoire quand on quitte l'ecran. */
    static void clear() {
        session++;
        READY.values().forEach(MinecraftClient.getInstance().getTextureManager()::destroyTexture);
        READY.clear();
        ASKED.clear();
    }

    /** PNG, JPEG, GIF ou WebP vers un carre SIZE x SIZE aux coins arrondis. */
    static int[] decode(byte[] data) throws Exception {
        return square(read(data));
    }

    static BufferedImage read(byte[] data) throws Exception {
        boolean webp = data.length > 12 && data[0] == 'R' && data[1] == 'I' && data[8] == 'W' && data[9] == 'E';
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            ImageReader reader = webp ? new WebPImageReaderSpi().createReaderInstance(null) : ImageIO.getImageReaders(in).next();
            try {
                reader.setInput(in);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 4096L * 4096L) throw new IllegalStateException("too big");
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    static int[] square(BufferedImage src) {
        // Reduction par moities : nette, sans crenelage
        while (src.getWidth() >= SIZE * 2 && src.getHeight() >= SIZE * 2) src = scale(src, src.getWidth() / 2, src.getHeight() / 2);
        int[] out = scale(src, SIZE, SIZE).getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
        double r = SIZE * 0.2;
        for (int i = 0; i < out.length; i++) {
            double x = i % SIZE + 0.5, y = i / SIZE + 0.5;
            double dx = Math.max(0, Math.max(r - x, x - (SIZE - r))), dy = Math.max(0, Math.max(r - y, y - (SIZE - r)));
            double cover = Math.max(0, Math.min(1, r - Math.sqrt(dx * dx + dy * dy) + 0.5));
            out[i] = (int) ((out[i] >>> 24) * cover) << 24 | out[i] & 0xFFFFFF;
        }
        return out;
    }

    private static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }
}
