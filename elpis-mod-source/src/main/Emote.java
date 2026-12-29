package com.elpisclient;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Une emote : 25 courbes a 20 images par seconde, fabriquees par atelier/emotes.js. */
final class Emote {
    private static final String[] NAMES = {"x", "y", "z", "rx", "ry", "rz", "k", "b0", "b1", "b2", "h0", "h1", "h2",
            "ra0", "ra1", "ra2", "la0", "la1", "la2", "rl0", "rl1", "rl2", "ll0", "ll1", "ll2"};
    private static final int LEGS = 6; // courbe "k" : longueur des jambes en %
    static final int BODY = 0, HEAD = 1, RARM = 2, LARM = 3, RLEG = 4, LLEG = 5;

    final String id, name, cat, rarity, fx;
    final int price;
    final float len;
    final boolean once;
    private final short[][] curves = new short[NAMES.length][];

    Emote(JsonObject json) {
        id = json.get("id").getAsString();
        name = json.get("name").getAsString();
        cat = json.get("cat").getAsString();
        rarity = json.get("rarity").getAsString();
        price = json.get("price").getAsInt();
        len = json.get("len").getAsFloat();
        once = json.has("once");
        fx = json.has("fx") ? json.get("fx").getAsString() : null;
        JsonObject k = json.getAsJsonObject("k");
        for (int c = 0; c < NAMES.length; c++) {
            if (!k.has(NAMES[c])) continue;
            JsonArray list = k.getAsJsonArray(NAMES[c]);
            curves[c] = new short[list.size()];
            for (int i = 0; i < list.size(); i++) curves[c][i] = list.get(i).getAsShort();
        }
    }

    /** Temps d'un apercu : une emote qui ne boucle pas recommence apres une petite pause. */
    float demo(float seconds) {
        return once ? seconds % (len + 0.7f) : seconds;
    }

    private float curve(int c, float frame) {
        short[] list = curves[c];
        if (list == null) return c == LEGS ? 100 : 0;
        int i = Math.min((int) frame, list.length - 1), j = Math.min(i + 1, list.length - 1);
        return list[i] + (list[j] - list[i]) * (frame - (int) frame);
    }

    /** Place chaque partie du corps dans le repere du modele, y vers le bas. Renvoie la longueur des jambes (1 = normale). */
    float pose(float seconds, Matrix4f[] out) {
        float f = (once ? Math.min(seconds, len) : seconds % len) * 20;
        Matrix4f root = turn(new Matrix4f().translation(curve(0, f) / 10, 12 + curve(1, f) / 10, curve(2, f) / 10), 3, f);
        turn(out[BODY].set(root), 7, f).translate(0, -12, 0);
        turn(out[HEAD].set(out[BODY]), 10, f);
        turn(out[RARM].set(out[BODY]).translate(-5, 2, 0), 13, f);
        turn(out[LARM].set(out[BODY]).translate(5, 2, 0), 16, f);
        turn(out[RLEG].set(root).translate(-1.9f, 0, 0), 19, f);
        turn(out[LLEG].set(root).translate(1.9f, 0, 0), 22, f);
        return curve(LEGS, f) / 100;
    }

    private Matrix4f turn(Matrix4f m, int c, float f) {
        return m.rotateZYX((float) Math.toRadians(curve(c + 2, f)), (float) Math.toRadians(curve(c + 1, f)), (float) Math.toRadians(curve(c, f)));
    }

    static Matrix4f[] parts() {
        Matrix4f[] parts = new Matrix4f[6];
        for (int i = 0; i < 6; i++) parts[i] = new Matrix4f();
        return parts;
    }

    private static final Matrix4f[] POSE = parts(); // thread de rendu seulement
    private static final Vector3f V = new Vector3f();

    /** Melange la pose au modele du joueur : weight va de 0 (Minecraft) a 1 (emote). */
    void apply(PlayerEntityModel model, float seconds, float weight) {
        float legs = pose(seconds, POSE);
        ModelPart[] parts = {model.body, model.head, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        for (int i = 0; i < 6; i++) {
            ModelPart p = parts[i];
            POSE[i].getTranslation(V);
            p.originX += (V.x - p.originX) * weight;
            p.originY += (V.y - p.originY) * weight;
            p.originZ += (V.z - p.originZ) * weight;
            angles(POSE[i], V);
            p.pitch = towards(p.pitch, V.x, weight);
            p.yaw = towards(p.yaw, V.y, weight);
            p.roll = towards(p.roll, V.z, weight);
            if (i >= RLEG) p.yScale += (legs - p.yScale) * weight;
        }
    }

    /** Angles x, y, z de ModelPart. A y = 90 degres pile, x et z tournent autour du meme axe : z prend tout. */
    static Vector3f angles(Matrix4f m, Vector3f out) {
        float y = (float) Math.asin(Math.max(-1, Math.min(1, -m.m02())));
        if (Math.abs(m.m02()) > 0.99999f) return out.set(0, y, (float) Math.atan2(-m.m10(), m.m11()));
        return out.set((float) Math.atan2(m.m12(), m.m22()), y, (float) Math.atan2(m.m01(), m.m00()));
    }

    private static float towards(float from, float to, float weight) {
        return from + (float) Math.IEEEremainder(to - from, Math.PI * 2) * weight;
    }
}
