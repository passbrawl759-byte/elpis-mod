package com.elpisclient;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Un cosmetique du catalogue Elpis. Le modele n'est construit que la premiere fois qu'on le voit. */
final class Cosmetic {
    record Piece(String bone, ModelPart part, boolean glow) {}
    private record Motion(ModelPart part, char axis, float rest, float amp, float speed, float shift) {}

    final String id, slot, cat, name, rarity;
    final int price;
    final boolean hideCape;
    final JsonObject json;
    private final Identifier texture;
    private final List<Motion> motions = new ArrayList<>();
    private List<Piece> pieces;

    Cosmetic(JsonObject json) {
        this.json = json;
        id = json.get("id").getAsString();
        slot = json.get("slot").getAsString();
        cat = json.has("cat") ? json.get("cat").getAsString() : "";
        JsonArray names = json.getAsJsonArray("name");
        name = names == null || names.isEmpty() ? id : names.get(Math.min(1, names.size() - 1)).getAsString(); // anglais
        rarity = json.has("rarity") ? json.get("rarity").getAsString() : "common";
        price = json.has("price") ? json.get("price").getAsInt() : 0;
        hideCape = json.has("hideCape") && json.get("hideCape").getAsBoolean();
        texture = Identifier.of("elpis", "cosmetic/" + id);
    }

    Identifier texture() {
        return texture;
    }

    /** Sur le thread de rendu. */
    List<Piece> pieces() {
        if (pieces != null) return pieces;
        pieces = List.of(); // un modele illisible reste invisible, sans nouvel essai a chaque image
        try {
            pieces = build();
        } catch (IOException | RuntimeException e) { // un modele mal forme ne doit jamais arreter le jeu
            motions.clear();
            System.err.println("[Elpis] Cosmetique illisible : " + texture + " " + e);
        }
        return pieces;
    }

    private List<Piece> build() throws IOException {
        List<Piece> made = new ArrayList<>();
        JsonArray size = json.getAsJsonArray("size"), parts = json.getAsJsonArray("parts");
        for (boolean glow : new boolean[]{false, true}) {
            if (!has(parts, glow)) continue;
            ModelData data = new ModelData();
            for (int i = 0; i < parts.size(); i++) describe(data.getRoot(), parts.get(i).getAsJsonObject(), i, glow);
            ModelPart root = TexturedModelData.of(data, size.get(0).getAsInt(), size.get(1).getAsInt()).createModel();
            for (int i = 0; i < parts.size(); i++) {
                JsonObject part = parts.get(i).getAsJsonObject();
                ModelPart model = root.getChild(String.valueOf(i));
                motions(model, part);
                made.add(new Piece(part.get("bone").getAsString(), model, glow));
            }
        }
        NativeImage image = NativeImage.read(new ByteArrayInputStream(Base64.getDecoder().decode(json.get("tex").getAsString())));
        MinecraftClient.getInstance().getTextureManager().registerTexture(texture, new NativeImageBackedTexture(texture::toString, image));
        return made;
    }

    void animate(float seconds) {
        for (Motion m : motions) {
            float angle = m.rest + (float) Math.sin(seconds * m.speed + m.shift) * m.amp;
            if (m.axis == 'x') m.part.pitch = angle;
            else if (m.axis == 'y') m.part.yaw = angle;
            else m.part.roll = angle;
        }
    }

    private static boolean glows(JsonObject part) {
        return part.has("glow") && part.get("glow").getAsBoolean();
    }

    private static boolean has(JsonArray parts, boolean glow) {
        for (JsonElement e : parts) {
            JsonObject part = e.getAsJsonObject();
            if (part.has("b") && glows(part) == glow || part.has("c") && has(part.getAsJsonArray("c"), glow)) return true;
        }
        return false;
    }

    private static void describe(ModelPartData parent, JsonObject part, int index, boolean glow) {
        ModelPartBuilder builder = ModelPartBuilder.create();
        if (part.has("b") && glows(part) == glow) for (JsonElement e : part.getAsJsonArray("b")) {
            JsonObject box = e.getAsJsonObject();
            float[] o = numbers(box, "o"), s = numbers(box, "s"), uv = numbers(box, "uv");
            builder.uv((int) uv[0], (int) uv[1]).cuboid(o[0], o[1], o[2], s[0], s[1], s[2],
                    new Dilation(box.has("g") ? box.get("g").getAsFloat() : 0));
        }
        float[] p = numbers(part, "p"), r = numbers(part, "r");
        ModelPartData made = parent.addChild(String.valueOf(index), builder, ModelTransform.of(p[0], p[1], p[2],
                (float) Math.toRadians(r[0]), (float) Math.toRadians(r[1]), (float) Math.toRadians(r[2])));
        if (part.has("c")) {
            JsonArray children = part.getAsJsonArray("c");
            for (int i = 0; i < children.size(); i++) describe(made, children.get(i).getAsJsonObject(), i, glow);
        }
    }

    private void motions(ModelPart model, JsonObject part) {
        if (part.has("a")) {
            JsonArray a = part.getAsJsonArray("a");
            char axis = a.get(0).getAsString().charAt(0);
            motions.add(new Motion(model, axis, axis == 'x' ? model.pitch : axis == 'y' ? model.yaw : model.roll,
                    (float) Math.toRadians(a.get(1).getAsFloat()), a.get(2).getAsFloat(), a.get(3).getAsFloat()));
        }
        if (part.has("c")) {
            JsonArray children = part.getAsJsonArray("c");
            for (int i = 0; i < children.size(); i++) motions(model.getChild(String.valueOf(i)), children.get(i).getAsJsonObject());
        }
    }

    static float[] numbers(JsonObject json, String key) {
        float[] out = new float[3];
        if (json.has(key)) for (int i = 0; i < json.getAsJsonArray(key).size(); i++) out[i] = json.getAsJsonArray(key).get(i).getAsFloat();
        return out;
    }
}