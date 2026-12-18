package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.farming.KitchenService;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record KitchenActPayload(byte act, String part, int index) implements CustomPacketPayload {
   public static final byte USE = 0;
   public static final byte HOLD = 1;
   public static final byte RELEASE = 2;
   public static final byte CANCEL = 3;
   public static final Type<KitchenActPayload> TYPE = new Type(BlockClover.id("kitchen_act"));
   public static final StreamCodec<ByteBuf, KitchenActPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BYTE,
      KitchenActPayload::act,
      ByteBufCodecs.stringUtf8(8),
      KitchenActPayload::part,
      ByteBufCodecs.VAR_INT,
      KitchenActPayload::index,
      KitchenActPayload::new
   );

   public Type<KitchenActPayload> type() {
      return TYPE;
   }

   public static void handle(KitchenActPayload act, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         KitchenService.act(player, act);
      }
   }
}
