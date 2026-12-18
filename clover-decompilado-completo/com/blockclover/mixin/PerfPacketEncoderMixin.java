package com.blockclover.mixin;

import com.blockclover.performance.PerfTraffic;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({PacketEncoder.class})
abstract class PerfPacketEncoderMixin {
   @Inject(
      method = {"encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V"},
      at = {@At("RETURN")}
   )
   private void blockclover$sent(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf output, CallbackInfo ci) {
      PerfTraffic.record(packet, PacketFlow.CLIENTBOUND, output.readableBytes());
   }
}
