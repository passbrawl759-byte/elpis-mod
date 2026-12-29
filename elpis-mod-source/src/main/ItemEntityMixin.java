package com.elpisclient.mixin;

import com.elpisclient.ElpisModule;
import com.elpisclient.ModRegistry;
import com.elpisclient.Visuals;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
public class ItemEntityMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V";

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/ItemEntity;Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;F)V", at = @At("RETURN"), require = 0)
    private void elpis$glow(ItemEntity entity, ItemEntityRenderState state, float tickProgress, CallbackInfo ci) {
        if (state.outlineColor != 0) return;
        int color = Visuals.glow(entity);
        if (color != 0) state.outlineColor = color;
    }

    /** Plus de flottement : l'objet reste au sol. */
    @Redirect(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/MathHelper;sin(D)F"), require = 0)
    private float elpis$still(double value) {
        return ModRegistry.isOn("item_physics") ? -1f : MathHelper.sin(value);
    }

    /** Plus de rotation : chaque objet garde son angle. */
    @Redirect(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/ItemEntity;getRotation(FF)F"), require = 0)
    private float elpis$angle(float age, float offset) {
        return ModRegistry.isOn("item_physics") ? offset * 5f : ItemEntity.getRotation(age, offset);
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;multiply(Lorg/joml/Quaternionfc;)V", shift = At.Shift.AFTER), require = 0)
    private void elpis$flat(ItemEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
        ElpisModule m = ModRegistry.get("item_physics");
        if (!m.enabled) return;
        float size = m.s("size").floatValue() / 100f;
        matrices.scale(size, size, size);
        // Un bloc a une epaisseur : il reste droit, seuls les objets plats se couchent
        if (state.itemRenderState.getModelBoundingBox().getLengthZ() > 0.0625) return;
        matrices.translate(0f, -(float) state.itemRenderState.getModelBoundingBox().getLengthY() / 2f + 0.03f, 0f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90f - m.s("tilt").floatValue()));
    }
}
