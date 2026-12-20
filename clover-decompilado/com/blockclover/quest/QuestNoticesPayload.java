package com.blockclover.quest;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record QuestNoticesPayload(List<QuestState.Notice> notices) implements CustomPacketPayload {
   public static final Type<QuestNoticesPayload> TYPE = new Type(BlockClover.id("quest_notices"));
   public static final StreamCodec<ByteBuf, QuestNoticesPayload> STREAM_CODEC = ByteBufCodecs.stringUtf8(65536)
      .map(
         s -> new QuestNoticesPayload(List.of((QuestState.Notice[])QuestSyncPayload.GSON.fromJson(s, QuestState.Notice[].class))),
         p -> QuestSyncPayload.GSON.toJson(p.notices.toArray())
      );

   public Type<QuestNoticesPayload> type() {
      return TYPE;
   }
}
