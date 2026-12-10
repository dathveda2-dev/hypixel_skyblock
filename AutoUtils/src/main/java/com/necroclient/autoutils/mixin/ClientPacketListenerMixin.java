package com.necroclient.autoutils.mixin;

import com.necroclient.autoutils.HarpSolver;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
    private void autoutils$onContainerSetSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        HarpSolver.onContainerSetSlot(packet.getContainerId(), packet.getSlot(), packet.getItem());
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void autoutils$onContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        HarpSolver.onContainerContent(packet.containerId());
    }
}
