package com.blockclover.quest;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record QuestDialoguePayload(
   int token, String npc, int entityId, String speaker, String speakerName, String text, List<QuestDialoguePayload.Reply> replies
) implements CustomPacketPayload {
   public static final Type<QuestDialoguePayload> TYPE = new Type(BlockClover.id("quest_dialogue"));
   public static final StreamCodec<ByteBuf, QuestDialoguePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      QuestDialoguePayload::token,
      ByteBufCodecs.stringUtf8(64),
      QuestDialoguePayload::npc,
      ByteBufCodecs.VAR_INT,
      QuestDialoguePayload::entityId,
      ByteBufCodecs.stringUtf8(64),
      QuestDialoguePayload::speaker,
      ByteBufCodecs.stringUtf8(256),
      QuestDialoguePayload::speakerName,
      ByteBufCodecs.stringUtf8(256),
      QuestDialoguePayload::text,
      QuestDialoguePayload.Reply.STREAM_CODEC.apply(ByteBufCodecs.list(16)),
      QuestDialoguePayload::replies,
      QuestDialoguePayload::new
   );

   public Type<QuestDialoguePayload> type() {
      return TYPE;
   }

   public record Reply(int index, String text) {
      static final StreamCodec<ByteBuf, QuestDialoguePayload.Reply> STREAM_CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT,
         QuestDialoguePayload.Reply::index,
         ByteBufCodecs.stringUtf8(256),
         QuestDialoguePayload.Reply::text,
         QuestDialoguePayload.Reply::new
      );
   }
}
