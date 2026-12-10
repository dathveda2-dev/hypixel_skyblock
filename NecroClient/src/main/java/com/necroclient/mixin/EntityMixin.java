package com.necroclient.mixin;

import com.necroclient.module.ModuleManager;
import com.necroclient.render.EntityEspRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void necroclient$showHiddenEntities(Player viewer, CallbackInfoReturnable<Boolean> cir) {
        ModuleManager mm = ModuleManager.getInstance();
        Entity self = (Entity) (Object) this;

        if (mm.entityEsp.isEnabled() && mm.espInvis.getValue() && self instanceof Player) {
            cir.setReturnValue(false);
            return;
        }

        if (!mm.shadyAddons.isEnabled()) return;

        if (mm.shadyHideSummons.getValue() && self.hasCustomName() && self.getCustomName() != null) {
            String name = self.getCustomName().getString();
            if (name.contains("'s ") && (name.contains("Tank Zombie") || name.contains("Admin") || name.contains("Soul"))) {
                cir.setReturnValue(true);
                return;
            }
        }
        if (mm.shadyShowHidden.getValue()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void necroclient$espGlowColor(CallbackInfoReturnable<Integer> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        int col = EntityEspRenderer.getGlowColor(mc, (Entity) (Object) this);
        if (col >= 0) {
            cir.setReturnValue(col);
        }
    }
}
