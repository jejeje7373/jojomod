package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.PagePresentation;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record NewBookMomentPayload() implements CustomPacketPayload {
   public static final Type<NewBookMomentPayload> TYPE = new Type(BlockClover.id("new_book_moment"));
   public static final StreamCodec<ByteBuf, NewBookMomentPayload> CODEC = StreamCodec.unit(new NewBookMomentPayload());

   public Type<NewBookMomentPayload> type() {
      return TYPE;
   }

   public static void handle(NewBookMomentPayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            PagePresentation.presentBook(player);
         }
      });
   }
}
