package com.elpisclient;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.Util;

/** Dessine les cosmetiques accroches au corps du joueur. */
final class CosmeticFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    CosmeticFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        if (state.invisible || state.spectator) return;
        float seconds = Util.getMeasuringTimeMs() % 3_600_000L / 1000f;
        for (Cosmetic cosmetic : CosmeticManager.wornBy(state.id)) {
            boolean back = cosmetic.slot.equals("back"), head = cosmetic.slot.equals("head") || cosmetic.slot.equals("face");
            if (back && state.equippedChestStack.contains(DataComponentTypes.GLIDER)) continue; // l'elytre prend la place
            if (cosmetic.slot.equals("feet") && !state.equippedFeetStack.isEmpty()) continue;

            var pieces = cosmetic.pieces();
            cosmetic.animate(seconds);
            RenderLayer layer = RenderLayers.entityCutoutNoCull(cosmetic.texture());
            for (Cosmetic.Piece piece : pieces) {
                matrices.push();
                getContextModel().getRootPart().applyTransform(matrices);
                bone(piece.bone()).applyTransform(matrices);
                if (piece.bone().endsWith("arm") && state.skinTextures.model() == PlayerSkinType.SLIM) { // bras fins : 3 pixels au lieu de 4
                    matrices.translate(piece.bone().equals("larm") ? -0.015625f : 0.015625f, 0, 0);
                    matrices.scale(0.75f, 1, 1);
                }
                if (head && !state.equippedHeadStack.isEmpty()) { // par-dessus le casque
                    matrices.translate(0, -0.25f, 0);
                    matrices.scale(1.16f, 1.16f, 1.16f);
                    matrices.translate(0, 0.25f, 0);
                } else if (back && !state.equippedChestStack.isEmpty()) {
                    matrices.translate(0, 0, 0.0625f); // derriere le plastron
                }
                queue.submitModelPart(piece.part(), matrices, layer,
                        piece.glow() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light,
                        LivingEntityRenderer.getOverlay(state, 0), null, false, false, -1, null, state.outlineColor);
                matrices.pop();
            }
        }
    }

    private ModelPart bone(String name) {
        PlayerEntityModel model = getContextModel();
        return switch (name) {
            case "head" -> model.head;
            case "rarm" -> model.rightArm;
            case "larm" -> model.leftArm;
            case "rleg" -> model.rightLeg;
            case "lleg" -> model.leftLeg;
            default -> model.body;
        };
    }
}