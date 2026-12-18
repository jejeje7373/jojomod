package com.blockclover.quest;

import com.blockclover.BlockClover;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record QuestSyncPayload(QuestView view, int timeOfDay) implements CustomPacketPayload {
   static final Gson GSON = new Gson();
   public static final Type<QuestSyncPayload> TYPE = new Type(BlockClover.id("quest_sync"));
   public static final StreamCodec<ByteBuf, QuestSyncPayload> STREAM_CODEC = ByteBufCodecs.stringUtf8(262144)
      .map(QuestSyncPayload::read, QuestSyncPayload::write);

   private static QuestSyncPayload read(String json) {
      JsonObject object = JsonParser.parseString(json).getAsJsonObject();
      int time = object.has("storyTime") ? object.get("storyTime").getAsInt() : 0;
      return new QuestSyncPayload((QuestView)GSON.fromJson(object, QuestView.class), time);
   }

   private String write() {
      JsonObject object = GSON.toJsonTree(this.view).getAsJsonObject();
      object.addProperty("storyTime", this.timeOfDay);
      return GSON.toJson(object);
   }

   public Type<QuestSyncPayload> type() {
      return TYPE;
   }
}
