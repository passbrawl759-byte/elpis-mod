package com.elpisclient;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Apparence des menus Elpis (couleur, coins, animations...) et image de fond du menu principal. */
public final class Look {
    /** Les memes themes que le launcher. Le texte blanc reste lisible sur chacun (contraste 4,5 minimum). */
    static final int[] COLORS = {
        0xFFE4163A, 0xFFD6249F, 0xFF8B45E0, 0xFF2F6FE4, 0xFF0E7FA8, 0xFF0A8554, 0xFF4B8410, 0xFFA06A00, 0xFFCC4400, 0xFF5F6B7C
    };
    static final String[] NAMES = {
        "Cherry", "Neon", "Amethyst", "Ocean", "Frost", "Emerald", "Toxic", "Gold", "Lava", "Steel"
    };

    /** Pas dans ModRegistry.ALL : c'est une page de reglages, pas un mod. */
    static final ElpisModule MOD = new ElpisModule("look", "Appearance", "Make the menus yours.", ModCategory.VISUAL, Items.PAINTING)
            .tick(mc -> { })
            .set(Setting.color("theme", "Theme color", COLORS[0]).palette(COLORS),
                    Setting.slider("panel", "Window opacity", 40, 100, 5, 85, "%"),
                    Setting.choice("corners", "Corners", 1, "Square", "Soft", "Round"),
                    Setting.choice("layout", "Mods layout", 0, "Grid", "Compact", "List"),
                    Setting.bool("anim", "Animations", true),
                    Setting.choice("scene", "Main menu background", 0, "Cherry grove", "My view", "Flower valley"),
                    Setting.slider("dark", "Background darkness", 0, 90, 5, 30, "%"),
                    Setting.bool("move", "Moving background", true),
                    Setting.choice("fx", "Falling effect", 0, "Petals", "Snow", "Embers", "Off"),
                    Setting.bool("skin", "Elpis style in every menu", true),
                    Setting.choice("ingame", "Menus while playing", 0, "Same image", "See the game"));

    private static final Identifier CHERRY = Identifier.of("elpis", "textures/gui/title_cherry.png");
    private static final Identifier VALLEY = Identifier.of("elpis", "textures/gui/title_bg.png");
    private static final Identifier MINE = Identifier.of("elpis", "dynamic/background");
    private static final int WAIT = 40;

    static Identifier scene = CHERRY;
    static int sceneW = 1920;
    static int sceneH = 1080;

    private static boolean asked;
    private static int countdown = -1;
    private static boolean hudWasHidden;

    private Look() {}

    static boolean anim() {
        return MOD.s("anim").bool();
    }

    /** Relu a chaque image : un reglage change se voit tout de suite. */
    static void apply() {
        Ui.theme(MOD.s("theme").color(), MOD.s("panel").floatValue() / 100f);
        Ui.round = new float[] {0.25f, 1f, 1.7f}[MOD.s("corners").intValue()];
        int choice = MOD.s("scene").intValue();
        boolean mine = choice == 1;
        if (mine && !asked) {
            asked = true;
            Util.getIoWorkerExecutor().execute(Look::read);
        }
        if (choice == 2) use(VALLEY, 1308, 736);
        else if (mine && mineW > 0) use(MINE, mineW, mineH);
        else use(CHERRY, 1920, 1080);
    }

    private static int mineW;
    private static int mineH;

    private static void use(Identifier id, int w, int h) {
        scene = id;
        sceneW = w;
        sceneH = h;
    }

    static Path file() {
        return ElpisConfig.dir().resolve("background.png");
    }

    private static void read() {
        if (!Files.exists(file())) return;
        try (InputStream in = Files.newInputStream(file())) {
            NativeImage img = NativeImage.read(in);
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.execute(() -> {
                mineW = img.getWidth();
                mineH = img.getHeight();
                mc.getTextureManager().registerTexture(MINE, new Smooth(img));
            });
        } catch (Exception e) {
            e.printStackTrace(); // Image abimee : le fond d'Elpis reste
        }
    }

    /** Photo du jeu sans interface, avec les shaders actifs. */
    static void capture() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || countdown >= 0) return;
        hudWasHidden = mc.options.hudHidden;
        mc.setScreen(null);
        mc.options.hudHidden = true;
        countdown = WAIT; // les shaders ont besoin d'un moment pour etre nets
    }

    static void tick(MinecraftClient mc) {
        if (countdown < 0) return;
        if (mc.world == null || mc.currentScreen != null) {
            finish(mc, "Capture cancelled.");
            return;
        }
        if (--countdown > 0) return;
        ScreenshotRecorder.takeScreenshot(mc.getFramebuffer(), img -> Util.getIoWorkerExecutor().execute(() -> {
            try (img) {
                Path part = ElpisConfig.dir().resolve("background.part");
                img.writeTo(part);
                Files.move(part, file(), StandardCopyOption.REPLACE_EXISTING);
                read();
                mc.execute(() -> {
                    asked = true;
                    MOD.s("scene").set(1);
                    ElpisConfig.save();
                    message(mc, "Saved! Your view is now behind the main menu.");
                });
            } catch (Exception e) {
                e.printStackTrace();
                mc.execute(() -> message(mc, "Could not save the picture."));
            }
        }));
        finish(mc, null);
    }

    private static void finish(MinecraftClient mc, String text) {
        countdown = -1;
        mc.options.hudHidden = hudWasHidden;
        if (text != null) message(mc, text);
    }

    private static void message(MinecraftClient mc, String text) {
        mc.inGameHud.setOverlayMessage(Text.literal(text), false);
    }

    /** Image de fond avec zoom lent, voile sombre et effet qui tombe. */
    static void landscape(DrawContext ctx, int width, int height) {
        double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
        boolean move = MOD.s("move").bool();
        float zoom = move ? 1.10f + 0.06f * (float) Math.sin(t * 0.12) : 1f;
        int iw = sceneW;
        int ih = sceneH;
        float scale = Math.max(width / (float) iw, height / (float) ih) * zoom;
        float slide = move ? (float) Math.sin(t * 0.07) * width * 0.015f : 0f;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate((width - iw * scale) / 2f + slide, (height - ih * scale) / 2f);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, scene, 0, 0, 0f, 0f, iw, ih, iw, ih);
        ctx.getMatrices().popMatrix();

        int dark = (int) (2.55 * MOD.s("dark").value);
        int tint = Ui.mix(0xFF000000, Ui.ACCENT, 0.07f);
        ctx.fillGradient(0, 0, width, height, Ui.alpha(tint, dark / 2), Ui.alpha(tint, Math.min(245, dark * 5 / 4)));
        if (anim()) falling(ctx, width, height, t, MOD.s("fx").intValue());
    }

    private static void falling(DrawContext ctx, int width, int height, double t, int fx) {
        if (fx == 3) return;
        int[] pink = {0xE0F7BFDD, 0xD0E9A6F0, 0xE0FFE3EE};
        for (int i = 0; i < 34; i++) {
            double speed = 9 + (i * 7) % 13;
            double fall = (i * 53 + t * speed) % (height + 20) - 10;
            double x = (i * 97 + t * speed * 0.6 + Math.sin(t + i) * 8) % (width + 20) - 10;
            ctx.getMatrices().pushMatrix();
            if (fx == 0) {
                ctx.getMatrices().translate((float) x, (float) fall);
                ctx.getMatrices().rotate((float) (t * (0.4 + i % 5 * 0.15) + i));
                Ui.petal(ctx, 5 + i % 4, pink[i % 3]);
            } else {
                boolean ember = fx == 2;
                ctx.getMatrices().translate((float) x, (float) (ember ? height - fall : fall));
                float s = (ember ? 1.2f : 1.4f) + i % 3 * 0.6f;
                ctx.getMatrices().scale(s, s);
                int a = ember ? (int) (120 + 100 * Math.sin(t * 3 + i)) : 150 + i % 4 * 25;
                Ui.rrect(ctx, 0, 0, 1, 1, 99, Ui.alpha(ember ? Ui.ACCENT_LIGHT : 0xFFFFFFFF, a));
            }
            ctx.getMatrices().popMatrix();
        }
    }

    /** Texture lissee quand elle est agrandie ou reduite. */
    static final class Smooth extends NativeImageBackedTexture {
        Smooth(NativeImage img) {
            super(() -> "elpis smooth", img);
            sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        }
    }
}
