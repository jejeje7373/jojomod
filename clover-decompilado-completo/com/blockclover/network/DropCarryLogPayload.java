package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.quest.site.Drills;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record DropCarryLogPayload() implements CustomPacketPayload {
   public static final DropCarryLogPayload INSTANCE = new DropCarryLogPayload();
   public static final Type<DropCarryLogPayload> TYPE = new Type(BlockClover.id("drop_carry_log"));
   public static final StreamCodec<ByteBuf, DropCarryLogPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

   public static void handle(DropCarryLogPayload request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
         Drills.dropByPlayer(player);
      }
   }

   public Type<DropCarryLogPayload> type() {
      return TYPE;
   }
}
