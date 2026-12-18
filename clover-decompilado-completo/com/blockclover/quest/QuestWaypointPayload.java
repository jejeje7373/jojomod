package com.blockclover.quest;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record QuestWaypointPayload(
   boolean shown,
   boolean travel,
   String dimension,
   String placeName,
   String npc,
   double x,
   double y,
   double z,
   float radius,
   boolean pointTarget,
   float areaRadius,
   float leaveMargin
) implements CustomPacketPayload {
   public static final QuestWaypointPayload NONE = new QuestWaypointPayload(false, false, "", "", "", 0.0, 0.0, 0.0, 0.0F);
   public static final Type<QuestWaypointPayload> TYPE = new Type(BlockClover.id("quest_waypoint"));
   private static final StreamCodec<ByteBuf, String> DIM_CODEC = ByteBufCodecs.stringUtf8(128);
   private static final StreamCodec<ByteBuf, String> PLACE_CODEC = ByteBufCodecs.stringUtf8(256);
   private static final StreamCodec<ByteBuf, String> NPC_CODEC = ByteBufCodecs.stringUtf8(64);
   public static final StreamCodec<ByteBuf, QuestWaypointPayload> STREAM_CODEC = StreamCodec.of(
      (buf, v) -> {
         ByteBufCodecs.BOOL.encode(buf, v.shown);
         ByteBufCodecs.BOOL.encode(buf, v.travel);
         DIM_CODEC.encode(buf, v.dimension);
         PLACE_CODEC.encode(buf, v.placeName);
         NPC_CODEC.encode(buf, v.npc);
         ByteBufCodecs.DOUBLE.encode(buf, v.x);
         ByteBufCodecs.DOUBLE.encode(buf, v.y);
         ByteBufCodecs.DOUBLE.encode(buf, v.z);
         ByteBufCodecs.FLOAT.encode(buf, v.radius);
         ByteBufCodecs.BOOL.encode(buf, v.pointTarget);
         ByteBufCodecs.FLOAT.encode(buf, v.areaRadius);
         ByteBufCodecs.FLOAT.encode(buf, v.leaveMargin);
      },
      buf -> new QuestWaypointPayload(
         (Boolean)ByteBufCodecs.BOOL.decode(buf),
         (Boolean)ByteBufCodecs.BOOL.decode(buf),
         (String)DIM_CODEC.decode(buf),
         (String)PLACE_CODEC.decode(buf),
         (String)NPC_CODEC.decode(buf),
         (Double)ByteBufCodecs.DOUBLE.decode(buf),
         (Double)ByteBufCodecs.DOUBLE.decode(buf),
         (Double)ByteBufCodecs.DOUBLE.decode(buf),
         (Float)ByteBufCodecs.FLOAT.decode(buf),
         (Boolean)ByteBufCodecs.BOOL.decode(buf),
         (Float)ByteBufCodecs.FLOAT.decode(buf),
         (Float)ByteBufCodecs.FLOAT.decode(buf)
      )
   );

   public QuestWaypointPayload(boolean shown, boolean travel, String dimension, String placeName, String npc, double x, double y, double z, float radius) {
      this(shown, travel, dimension, placeName, npc, x, y, z, radius, radius <= 0.5F, Math.max(3.0F, radius), 5.0F);
   }

   public Type<QuestWaypointPayload> type() {
      return TYPE;
   }
}
