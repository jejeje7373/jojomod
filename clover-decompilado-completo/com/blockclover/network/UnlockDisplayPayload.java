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

public record UnlockDisplayPayload(long token, boolean visible) implements CustomPacketPayload {
   public static final Type<UnlockDisplayPayload> TYPE = new Type(BlockClover.id("unlock_display"));
   public static final StreamCodec<ByteBuf, UnlockDisplayPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_LONG, UnlockDisplayPayload::token, ByteBufCodecs.BOOL, UnlockDisplayPayload::visible, UnlockDisplayPayload::new
   );

   public Type<UnlockDisplayPayload> type() {
      return TYPE;
   }

   public static void handle(UnlockDisplayPayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            PagePresentation.display(player, request.token(), request.visible());
         }
      });
   }
}
