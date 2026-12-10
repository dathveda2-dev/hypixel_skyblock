package com.necroclient.mixin;

import com.necroclient.module.ModuleManager;
import com.necroclient.render.ExplosionEffectRenderer;
import com.necroclient.shady.ShadyAddonsManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Unique
    private float necro$savedYaw;
    @Unique
    private float necro$savedPitch;
    @Unique
    private boolean necro$hasSaved;

    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void necroclient$beforeMovePlayer(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        ModuleManager mm = ModuleManager.getInstance();
        Minecraft mc = Minecraft.getInstance();
        if (mm.shadyAddons.isEnabled() && mm.shadyNoRotate.getValue() && mc != null && mc.player != null) {
            necro$savedYaw = mc.player.getYRot();
            necro$savedPitch = mc.player.getXRot();
            necro$hasSaved = true;
        } else {
            necro$hasSaved = false;
        }
    }

    @Inject(method = "handleMovePlayer", at = @At("RETURN"))
    private void necroclient$afterMovePlayer(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        if (!necro$hasSaved) return;
        necro$hasSaved = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.setYRot(necro$savedYaw);
            mc.player.setXRot(necro$savedPitch);
            mc.player.yRotO = necro$savedYaw;
            mc.player.xRotO = necro$savedPitch;
        }
    }

    @Inject(method = "handleExplosion", at = @At("HEAD"))
    private void necroclient$onExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
        ModuleManager mm = ModuleManager.getInstance();
        if (mm.customExplosions.isEnabled()) {
            ExplosionEffectRenderer.spawn(packet.center(), Math.max(2.6f, packet.radius()));
        }
    }

    @Inject(method = "handleParticleEvent", at = @At("HEAD"), cancellable = true)
    private void necroclient$onExplosionParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.customExplosions.isEnabled()) return;

        var type = packet.getParticle().getType();
        if (type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER) {
            float power = (type == ParticleTypes.EXPLOSION_EMITTER) ? 3.8f : 2.6f;
            ExplosionEffectRenderer.spawn(new Vec3(packet.getX(), packet.getY(), packet.getZ()), power);
            if (mm.explosionHideVanilla.getValue()) {
                ci.cancel();
            }
        }
    }

    @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
    private void necroclient$replaceExplosionSound(ClientboundSoundPacket packet, CallbackInfo ci) {
        ModuleManager mm = ModuleManager.getInstance();
        var soundHolder = packet.getSound();

        if (mm.explosionAudio.isEnabled() && mm.explosionCrystalSound.getValue()
            && soundHolder.equals(SoundEvents.GENERIC_EXPLODE)) {
            ExplosionEffectRenderer.playCrystalSound(new Vec3(packet.getX(), packet.getY(), packet.getZ()));
            ci.cancel();
            return;
        }

        if (!mm.soundFilter.isEnabled()) return;
        String soundId = soundHolder.getRegisteredName();
        if (mm.muteEnderman.getValue() && soundId.contains("enderman")) {
            ci.cancel();
        } else if (mm.muteWither.getValue() && soundId.contains("wither")) {
            ci.cancel();
        } else if (mm.mutePortal.getValue() && soundId.contains("portal")) {
            ci.cancel();
        } else if (mm.muteThunder.getValue() && (soundId.contains("lightning") || soundId.contains("thunder"))) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
    private void necroclient$onContainerSetSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        ShadyAddonsManager.onContainerSetSlot(packet.getContainerId(), packet.getSlot(), packet.getItem());
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void necroclient$onContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        ShadyAddonsManager.onContainerContent(packet.containerId());
    }
}
