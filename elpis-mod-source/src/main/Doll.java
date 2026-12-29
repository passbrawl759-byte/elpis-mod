package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Petit personnage du joueur dessine avec des rectangles : assez leger pour en animer des dizaines a la fois. */
final class Doll {
    // Boite : x y z l h p, puis sa place dans le skin, celle de sa surcouche et l'epaisseur de la surcouche
    private static final float[][] BOXES = {
            {-4, 0, -2, 8, 12, 4, 16, 16, 16, 32, 0.25f}, {-4, -8, -4, 8, 8, 8, 0, 0, 32, 0, 0.5f},
            {-3, -2, -2, 4, 12, 4, 40, 16, 40, 32, 0.25f}, {-1, -2, -2, 4, 12, 4, 32, 48, 48, 48, 0.25f},
            {-2, 0, -2, 4, 12, 4, 0, 16, 0, 32, 0.25f}, {-2, 0, -2, 4, 12, 4, 16, 48, 0, 48, 0.25f}};
    private static final int[] SHADE = {0xFFFFFFFF, 0xFFFFFFFF, 0xFFC4C4C8, 0xFFC4C4C8, 0xFFFFFFFF, 0xFF9A9AA2};

    private record Face(Matrix3x2f place, float u, float v, int w, int h, float depth, int shade) {}

    private static Supplier<SkinTextures> skin = DefaultSkinHelper::getSteve;
    private static final Matrix4f[] POSE = Emote.parts();
    private static final Vector3f A = new Vector3f(), B = new Vector3f(), D = new Vector3f();

    private Doll() {}

    /** Relit le skin du compte : a appeler en ouvrant un ecran. */
    static void refresh() {
        MinecraftClient mc = MinecraftClient.getInstance();
        CompletableFuture.supplyAsync(mc::getGameProfile).thenAcceptAsync(p -> skin = mc.getSkinProvider().supplySkinTextures(p, false), mc);
    }

    static SkinTextures skin() {
        return skin.get();
    }

    /** x, y : milieu du personnage. scale : pixels d'ecran par pixel de skin. */
    static void draw(DrawContext ctx, Emote emote, float seconds, float x, float y, float scale, float yaw, int tint) {
        SkinTextures skin = skin();
        Identifier texture = skin.body().texturePath();
        boolean slim = skin.model() == PlayerSkinType.SLIM;
        float legs = emote.pose(emote.demo(seconds), POSE);
        Matrix4f view = new Matrix4f().translation(x, y, 0).scale(scale).rotateX(-0.22f).rotateY(yaw).translate(0, -9, 0);
        List<Face> faces = new ArrayList<>();
        for (int i = 0; i < BOXES.length; i++) {
            Matrix4f m = new Matrix4f(view).mul(POSE[i]);
            if (i >= Emote.RLEG) m.scale(1, legs, 1);
            box(faces, m, BOXES[i], slim && (i == Emote.RARM || i == Emote.LARM), i == Emote.RARM);
        }
        faces.sort(Comparator.comparingDouble(f -> -f.depth));
        for (Face f : faces) {
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().mul(f.place);
            int color = Ui.faded((tint & 0xFF000000) | (f.shade & tint & 0xFFFFFF));
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, texture, 0, 0, f.u, f.v, f.w, f.h, f.w, f.h, 64, 64, color);
            ctx.getMatrices().popMatrix();
        }
    }

    private static void box(List<Face> out, Matrix4f m, float[] b, boolean slim, boolean right) {
        int w = slim ? 3 : (int) b[3], h = (int) b[4], d = (int) b[5];
        float x = slim && right ? b[0] + 1 : b[0];
        for (int layer = 0; layer < 2; layer++) {
            float g = layer * b[10], u = b[6 + layer * 2], v = b[7 + layer * 2];
            float x0 = x - g, y0 = b[1] - g, z0 = b[2] - g, x1 = x + w + g, y1 = b[1] + h + g, z1 = b[2] + d + g;
            face(out, m, x0, y0, z0, x1, y0, z0, x0, y1, z0, u + d, v + d, w, h, 0);
            face(out, m, x1, y0, z1, x0, y0, z1, x1, y1, z1, u + d + w + d, v + d, w, h, 1);
            face(out, m, x1, y0, z0, x1, y0, z1, x1, y1, z0, u + d + w, v + d, d, h, 2);
            face(out, m, x0, y0, z1, x0, y0, z0, x0, y1, z1, u, v + d, d, h, 3);
            face(out, m, x0, y0, z1, x1, y0, z1, x0, y0, z0, u + d, v, w, d, 4);
            face(out, m, x0, y1, z0, x1, y1, z0, x0, y1, z1, u + d + w, v, w, d, 5);
        }
    }

    /** Trois coins : haut gauche, haut droit, bas gauche. Une face qui tourne le dos n'est pas gardee. */
    private static void face(List<Face> out, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                             float dx, float dy, float dz, float u, float v, int w, int h, int side) {
        m.transformPosition(ax, ay, az, A);
        m.transformPosition(bx, by, bz, B);
        m.transformPosition(dx, dy, dz, D);
        float ex = B.x - A.x, ey = B.y - A.y, fx = D.x - A.x, fy = D.y - A.y;
        if (ex * fy - ey * fx <= 0) return;
        out.add(new Face(new Matrix3x2f(ex / w, ey / w, fx / h, fy / h, A.x, A.y), u, v, w, h, B.z + D.z, SHADE[side]));
    }
}
