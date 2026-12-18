package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.farming.CloverFarming;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record FarmActionPayload(String action, String value, int slot, long revision) implements CustomPacketPayload {
   public static final Type<FarmActionPayload> TYPE = new Type(BlockClover.id("farm_action"));
   public static final StreamCodec<ByteBuf, FarmActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(16),
      FarmActionPayload::action,
      ByteBufCodecs.stringUtf8(48),
      FarmActionPayload::value,
      ByteBufCodecs.VAR_INT,
      FarmActionPayload::slot,
      ByteBufCodecs.VAR_LONG,
      FarmActionPayload::revision,
      FarmActionPayload::new
   );

   public Type<FarmActionPayload> type() {
      return TYPE;
   }

   public static void handle(FarmActionPayload request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         CloverFarming.action(player, request);
      }
   }
}
