package com.blockclover.quest;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record QuestActionPayload(int action, String quest) implements CustomPacketPayload {
   public static final int CLOSE_DIALOGUE = 0;
   public static final int TRACK = 1;
   public static final int UNTRACK = 2;
   public static final int JOURNAL_OPENED = 3;
   public static final int MONTAGE_SEEN = 4;
   public static final int ABANDON = 5;
   public static final int ACTIONS = 6;
   public static final int MAX_QUEST_CHARS = 64;
   public static final Type<QuestActionPayload> TYPE = new Type(BlockClover.id("quest_action"));
   public static final StreamCodec<ByteBuf, QuestActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, QuestActionPayload::action, ByteBufCodecs.stringUtf8(64), QuestActionPayload::quest, QuestActionPayload::new
   );

   public static void handle(QuestActionPayload request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         QuestService.onAction(player, request);
      }
   }

   public Type<QuestActionPayload> type() {
      return TYPE;
   }
}
