package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverLotusCombat;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record LotusBoardPayload() implements CustomPacketPayload {
   public static final LotusBoardPayload INSTANCE = new LotusBoardPayload();
   public static final Type<LotusBoardPayload> TYPE = new Type(BlockClover.id("lotus_board"));
   public static final StreamCodec<ByteBuf, LotusBoardPayload> CODEC = StreamCodec.unit(INSTANCE);

   public Type<LotusBoardPayload> type() {
      return TYPE;
   }

   public static void handle(LotusBoardPayload request, IPayloadContext ctx) {
      ctx.enqueueWork(() -> {
         if (ctx.player() instanceof ServerPlayer player) {
            CloverLotusCombat.board(player);
         }
      });
   }
}
