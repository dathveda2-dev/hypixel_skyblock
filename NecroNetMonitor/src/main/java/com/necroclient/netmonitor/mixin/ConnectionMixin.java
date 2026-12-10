package com.necroclient.netmonitor.mixin;

import com.necroclient.netmonitor.NetTelemetryCollector;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Read-only Connection lifecycle, protocol-phase transition (BungeeCord/proxy state tracking),
 * and integrated-server (memory connection) fallback hook.
 */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Shadow
    @Final
    private PacketFlow receiving;

    @Shadow
    public abstract boolean isMemoryConnection();

    @Inject(method = "channelActive", at = @At("HEAD"))
    private void necroNet$onChannelActive(ChannelHandlerContext ctx, CallbackInfo ci) {
        if (this.receiving == PacketFlow.CLIENTBOUND) {
            NetTelemetryCollector.onConnect();
        }
    }

    @Inject(method = "setupInboundProtocol", at = @At("HEAD"))
    private <T extends PacketListener> void necroNet$onSetupInboundProtocol(
        ProtocolInfo<T> protocolInfo,
        T listener,
        CallbackInfo ci
    ) {
        if (this.receiving == PacketFlow.CLIENTBOUND && protocolInfo != null) {
            NetTelemetryCollector.onProtocolStateChange(protocolInfo.id().id());
        }
    }

    @Inject(
        method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
        at = @At("HEAD")
    )
    private void necroNet$onChannelRead(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        if (this.receiving == PacketFlow.CLIENTBOUND && this.isMemoryConnection() && packet != null) {
            NetTelemetryCollector.recordInbound(packet, 0);
        }
    }

    @Inject(method = "doSendPacket", at = @At("HEAD"))
    private void necroNet$onDoSendPacket(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        if (this.receiving == PacketFlow.CLIENTBOUND && this.isMemoryConnection() && packet != null) {
            NetTelemetryCollector.recordOutbound(packet, 0);
        }
    }

    @Inject(method = "channelInactive", at = @At("HEAD"))
    private void necroNet$onChannelInactive(ChannelHandlerContext ctx, CallbackInfo ci) {
        if (this.receiving == PacketFlow.CLIENTBOUND) {
            NetTelemetryCollector.onDisconnect();
        }
    }
}
