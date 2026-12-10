package com.necroclient.necroturbo.mixin;

import com.necroclient.necroturbo.TurboConfig;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void necroturbo$filterParticle(
        ParticleOptions options, double x, double y, double z,
        double xd, double yd, double zd,
        CallbackInfoReturnable<Particle> cir
    ) {
        if (TurboConfig.isMotionDropping()) {
            cir.setReturnValue(null);
            return;
        }
        if (!TurboConfig.particlesEnabled) return;

        int cap = TurboConfig.particleCapPerTick;
        if (cap <= 0 || TurboConfig.particlesSpawnedThisTick >= cap) {
            cir.setReturnValue(null);
            return;
        }

        if (TurboConfig.hasCamera) {
            double dx = x - TurboConfig.camX;
            double dy = y - TurboConfig.camY;
            double dz = z - TurboConfig.camZ;
            double maxD = TurboConfig.particleMaxDist;
            if (dx * dx + dy * dy + dz * dz > maxD * maxD) {
                cir.setReturnValue(null);
                return;
            }
        }

        if (options != null) {
            String path = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()).getPath();
            if (TurboConfig.blockExplosions && (path.contains("explosion") || path.contains("smoke") || path.equals("poof"))) {
                cir.setReturnValue(null);
                return;
            }
            if (TurboConfig.blockSpellSpam && (path.contains("enchant") || path.contains("witch")
                || path.contains("portal") || path.contains("dripping") || path.contains("flame")
                || path.contains("ambient") || path.contains("effect"))) {
                cir.setReturnValue(null);
                return;
            }
            if (TurboConfig.blockBlockBreak && (path.equals("block") || path.equals("block_crumble") || path.equals("item"))) {
                cir.setReturnValue(null);
                return;
            }
        }

        TurboConfig.particlesSpawnedThisTick++;
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void necroturbo$halfRateTick(CallbackInfo ci) {
        if (TurboConfig.frameEnabled && TurboConfig.halfRateParticleTick && (TurboConfig.tickCounter & 1L) == 1L) {
            ci.cancel();
        }
    }
}
