package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverPages;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PickMovePayload(int page) implements CustomPacketPayload {
   public static final Type<PickMovePayload> TYPE = new Type(BlockClover.id("pick_move"));
   public static final StreamCodec<ByteBuf, PickMovePayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(PickMovePayload::new, PickMovePayload::page);

   public PickMovePayload(int page) {
      page = Math.clamp((long)page, 0, 8);
      this.page = page;
   }

   public Type<PickMovePayload> type() {
      return TYPE;
   }

   public static void handle(PickMovePayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            CloverPages.pick(player, request.page());
         }
      });
   }
}
