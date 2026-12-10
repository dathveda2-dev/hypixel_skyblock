package com.necroclient.netmonitor.mixin;

import com.necroclient.netmonitor.NetTelemetryCollector;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Read-only observation hook on Minecraft's inbound PacketDecoder to capture exact
 * decoded packet types and wire payload byte sizes without altering network traffic.
 */
@Mixin(PacketDecoder.class)
public abstract class PacketDecoderMixin {
    @Unique
    private int necroNet$beforeReadableBytes;

    @Unique
    private int necroNet$beforeOutSize;

    @Inject(method = "decode", at = @At("HEAD"))
    private void necroNet$onDecodeHead(ChannelHandlerContext ctx, ByteBuf in, List<Object> out, CallbackInfo ci) {
        this.necroNet$beforeReadableBytes = in.readableBytes();
        this.necroNet$beforeOutSize = out.size();
    }

    @Inject(method = "decode", at = @At("RETURN"))
    private void necroNet$onDecodeReturn(ChannelHandlerContext ctx, ByteBuf in, List<Object> out, CallbackInfo ci) {
        int added = out.size() - this.necroNet$beforeOutSize;
        if (added <= 0) return;

        int consumed = Math.max(0, this.necroNet$beforeReadableBytes - in.readableBytes());
        int perPacketBytes = added == 1 ? consumed : Math.max(0, consumed / added);

        for (int i = this.necroNet$beforeOutSize; i < out.size(); i++) {
            Object obj = out.get(i);
            if (obj instanceof Packet<?> packet && packet.type().flow() == PacketFlow.CLIENTBOUND) {
                NetTelemetryCollector.recordInbound(packet, perPacketBytes);
            }
        }
    }
}
