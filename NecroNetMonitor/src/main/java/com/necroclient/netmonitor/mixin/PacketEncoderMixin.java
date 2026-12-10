package com.necroclient.netmonitor.mixin;

import com.necroclient.netmonitor.NetTelemetryCollector;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Read-only observation hook on Minecraft's outbound PacketEncoder to capture exact
 * encoded packet types and wire payload byte sizes without altering network traffic.
 */
@Mixin(PacketEncoder.class)
public abstract class PacketEncoderMixin {
    @Unique
    private int necroNet$beforeWriterIndex;

    @Inject(
        method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V",
        at = @At("HEAD")
    )
    private void necroNet$onEncodeHead(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf out, CallbackInfo ci) {
        this.necroNet$beforeWriterIndex = out.writerIndex();
    }

    @Inject(
        method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V",
        at = @At("RETURN")
    )
    private void necroNet$onEncodeReturn(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf out, CallbackInfo ci) {
        if (packet != null && packet.type().flow() == PacketFlow.SERVERBOUND) {
            int written = Math.max(0, out.writerIndex() - this.necroNet$beforeWriterIndex);
            NetTelemetryCollector.recordOutbound(packet, written);
        }
    }
}
