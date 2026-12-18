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

public record SelectGrimoirePayload(String edition) implements CustomPacketPayload {
   public static final Type<SelectGrimoirePayload> TYPE = new Type(BlockClover.id("select_grimoire"));
   public static final StreamCodec<ByteBuf, SelectGrimoirePayload> CODEC = ByteBufCodecs.stringUtf8(64)
      .map(SelectGrimoirePayload::new, SelectGrimoirePayload::edition);

   public Type<SelectGrimoirePayload> type() {
      return TYPE;
   }

   public static void handle(SelectGrimoirePayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            CloverPages.selectBook(player, request.edition());
         }
      });
   }
}
