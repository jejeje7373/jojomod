package com.blockclover.quest;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record QuestReplyPayload(int token, int index) implements CustomPacketPayload {
   public static final Type<QuestReplyPayload> TYPE = new Type(BlockClover.id("quest_reply"));
   public static final StreamCodec<ByteBuf, QuestReplyPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, QuestReplyPayload::token, ByteBufCodecs.VAR_INT, QuestReplyPayload::index, QuestReplyPayload::new
   );

   public static void handle(QuestReplyPayload request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         QuestService.onReply(player, request);
      }
   }

   public Type<QuestReplyPayload> type() {
      return TYPE;
   }
}
