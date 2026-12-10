package com.necroclient.necroturbo.mixin;

import com.necroclient.necroturbo.TurboConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void necroturbo$cullEntity(
        E entity, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir
    ) {
        if (entity == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && entity == mc.player) return;

        double dx = entity.getX() - camX;
        double dy = entity.getY() - camY;
        double dz = entity.getZ() - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (TurboConfig.cullingEnabled) {
            if (TurboConfig.hideXpOrbs && entity instanceof ExperienceOrb) {
                TurboConfig.culledEntitiesThisFrame++;
                cir.setReturnValue(false);
                return;
            }

            if (entity instanceof ItemEntity) {
                if (TurboConfig.hideItemDrops || distSq > TurboConfig.itemDropDist * TurboConfig.itemDropDist) {
                    TurboConfig.culledEntitiesThisFrame++;
                    cir.setReturnValue(false);
                    return;
                }
            }

            if (TurboConfig.hideDeadEntities && entity instanceof LivingEntity living && !living.isAlive()) {
                TurboConfig.culledEntitiesThisFrame++;
                cir.setReturnValue(false);
                return;
            }

            if (TurboConfig.hideArmorStands && entity instanceof ArmorStand) {
                if (distSq > TurboConfig.armorStandDist * TurboConfig.armorStandDist) {
                    TurboConfig.culledEntitiesThisFrame++;
                    cir.setReturnValue(false);
                    return;
                }
            }

            if (!(entity instanceof Player)) {
                double maxD = TurboConfig.entityMaxDist;
                if (distSq > maxD * maxD) {
                    TurboConfig.culledEntitiesThisFrame++;
                    cir.setReturnValue(false);
                    return;
                }
            }

            if (TurboConfig.behindBackCull && TurboConfig.isBehindCamera(entity.getX(), entity.getY() + 0.8, entity.getZ(), 36.0)) {
                TurboConfig.culledEntitiesThisFrame++;
                cir.setReturnValue(false);
                return;
            }
        }

        // Frame-cutting & Motion Detail Drop (DIY VRS)
        if (TurboConfig.frameEnabled && !(entity instanceof Player)) {
            if (TurboConfig.isMotionDropping() && distSq > 18.0 * 18.0) {
                TurboConfig.culledEntitiesThisFrame++;
                cir.setReturnValue(false);
                return;
            }
            if (TurboConfig.halfFrameEntityCut && TurboConfig.isOddFrame() && distSq > 12.0 * 12.0) {
                TurboConfig.culledEntitiesThisFrame++;
                cir.setReturnValue(false);
            }
        }
    }
}
