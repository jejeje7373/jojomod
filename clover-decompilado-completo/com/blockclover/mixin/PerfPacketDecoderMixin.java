package com.blockclover.mixin;

import com.blockclover.performance.PerfTraffic;
import com.llamalad7.mixinextras.sugar.Local;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.List;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({PacketDecoder.class})
abstract class PerfPacketDecoderMixin {
   @Inject(
      method = {"decode"},
      at = {@At("RETURN")}
   )
   private void blockclover$received(
      ChannelHandlerContext ctx, ByteBuf input, List<Object> out, CallbackInfo ci, @Local Packet<?> packet, @Local(ordinal = 0) int readableBytes
   ) {
      PerfTraffic.record(packet, PacketFlow.SERVERBOUND, readableBytes);
   }
}
