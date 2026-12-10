package com.necroclient.mixin;

import com.necroclient.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "hasEffect", at = @At("HEAD"), cancellable = true)
    private void necroclient$overrideClientEffects(Holder<MobEffect> effect, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || (Object) this != mc.player) {
            return;
        }
        ModuleManager mm = ModuleManager.getInstance();
        if (mm.fullbright.isEnabled() && effect.equals(MobEffects.NIGHT_VISION)) {
            cir.setReturnValue(true);
            return;
        }
        if (mm.clearSight.isEnabled() && (
            effect.equals(MobEffects.BLINDNESS)
                || effect.equals(MobEffects.DARKNESS)
                || effect.equals(MobEffects.NAUSEA)
        )) {
            cir.setReturnValue(false);
        }
    }
}
