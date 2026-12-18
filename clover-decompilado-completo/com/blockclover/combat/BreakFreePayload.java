package com.blockclover.combat;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record BreakFreePayload() implements CustomPacketPayload {
   public static final Type<BreakFreePayload> TYPE = new Type(BlockClover.id("break_free"));
   public static final StreamCodec<FriendlyByteBuf, BreakFreePayload> STREAM_CODEC = StreamCodec.unit(new BreakFreePayload());

   public Type<BreakFreePayload> type() {
      return TYPE;
   }

   static void handle(BreakFreePayload payload, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            Binds.press(player);
         }
      });
   }
}
