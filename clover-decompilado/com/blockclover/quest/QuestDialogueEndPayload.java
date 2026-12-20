package com.blockclover.quest;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record QuestDialogueEndPayload(QuestDialogueEndPayload.Reason reason) implements CustomPacketPayload {
   public static final Type<QuestDialogueEndPayload> TYPE = new Type(BlockClover.id("quest_dialogue_end"));
   public static final StreamCodec<ByteBuf, QuestDialogueEndPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT
      .map(
         i -> new QuestDialogueEndPayload(
            i >= 0 && i < QuestDialogueEndPayload.Reason.values().length ? QuestDialogueEndPayload.Reason.values()[i] : QuestDialogueEndPayload.Reason.CLOSED
         ),
         p -> p.reason.ordinal()
      );

   public Type<QuestDialogueEndPayload> type() {
      return TYPE;
   }

   public static enum Reason {
      DONE,
      CLOSED,
      FAR,
      DEATH,
      DIMENSION,
      SPEAKER_GONE,
      REPLACED,
      RELOAD,
      LOGOUT;
   }
}
