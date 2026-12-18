package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.PagePresentation;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record UnlockShownPayload(String move, boolean frontView) implements CustomPacketPayload {
   public static final Type<UnlockShownPayload> TYPE = new Type(BlockClover.id("unlock_shown"));
   public static final StreamCodec<ByteBuf, UnlockShownPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(64), UnlockShownPayload::move, ByteBufCodecs.BOOL, UnlockShownPayload::frontView, UnlockShownPayload::new
   );

   public UnlockShownPayload(String move) {
      this(move, false);
   }

   public Type<UnlockShownPayload> type() {
      return TYPE;
   }

   public static void handle(UnlockShownPayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            if (request.move().isEmpty()) {
               PagePresentation.ready(player, request.frontView());
            } else {
               PagePresentation.advance(player, request.move());
            }
         }
      });
   }
}
