package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.farming.FoodWheelService;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EatFoodPayload(boolean basket, int slot, String item) implements CustomPacketPayload {
   public static final Type<EatFoodPayload> TYPE = new Type(BlockClover.id("eat_food"));
   public static final StreamCodec<ByteBuf, EatFoodPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL,
      EatFoodPayload::basket,
      ByteBufCodecs.VAR_INT,
      EatFoodPayload::slot,
      ByteBufCodecs.stringUtf8(256),
      EatFoodPayload::item,
      EatFoodPayload::new
   );

   public Type<EatFoodPayload> type() {
      return TYPE;
   }

   public static void handle(EatFoodPayload request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         FoodWheelService.request(player, request);
      }
   }
}
