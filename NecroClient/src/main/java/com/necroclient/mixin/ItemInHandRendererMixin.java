package com.necroclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.necroclient.module.ModuleManager;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderItem", at = @At("HEAD"))
    private void necroclient$onRenderItem(
        LivingEntity entity, ItemStack stack, ItemDisplayContext context,
        PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci
    ) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.viewmodel.isEnabled()) return;

        if (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            float sign = (context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) ? -1.0f : 1.0f;
            poseStack.translate(mm.vmX.getFloat() * sign, mm.vmY.getFloat(), mm.vmZ.getFloat());
            float s = mm.vmScale.getFloat();
            poseStack.scale(s, s, s);
        }
    }
}
