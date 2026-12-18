package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverMeleeCombo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record BookBattlePayload(boolean active) implements CustomPacketPayload {
   public static final Type<BookBattlePayload> TYPE = new Type(BlockClover.id("book_battle"));
   public static final StreamCodec<ByteBuf, BookBattlePayload> CODEC = ByteBufCodecs.BOOL.map(BookBattlePayload::new, BookBattlePayload::active);

   public Type<BookBattlePayload> type() {
      return TYPE;
   }

   public static void handle(BookBattlePayload payload, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            CloverMeleeCombo.bookBattle(player, payload.active());
         }
      });
   }
}
