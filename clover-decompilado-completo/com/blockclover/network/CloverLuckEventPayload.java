package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CloverLuckEventPayload(
   int casterId, String move, long start, String event, int step, int targetId, Vec3 origin, Vec3 pos, float yaw, long tick, int flags
) implements CustomPacketPayload {
   public static final int FLAG_GLOVED = 1;
   public static final int FLAG_OVERCHARGED = 2;
   public static final int FLAG_RANGED_COUNTER = 4;
   public static final int SKILL_SFX_SPARK_TRAVEL = 1;
   public static final int SKILL_SFX_SPARK_HIT = 2;
   public static final int SKILL_SFX_SPARK_HIT_FORKED = 3;
   public static final int SKILL_SFX_SPARK_SLOW = 4;
   public static final int SKILL_SFX_SPARK_SNUFF = 5;
   public static final int SKILL_SFX_CUFF_READY = 7;
   public static final int SKILL_SFX_CUFF_ABSORB = 8;
   public static final int SKILL_SFX_CIRCUIT_CLICK = 9;
   public static final int SKILL_SFX_REFUND_CLICK = 10;
   public static final Type<CloverLuckEventPayload> TYPE = new Type(BlockClover.id("luck_event"));
   public static final StreamCodec<FriendlyByteBuf, CloverLuckEventPayload> CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeVarInt(p.casterId);
         b.writeUtf(p.move, 80);
         b.writeVarLong(p.start);
         b.writeUtf(p.event, 16);
         b.writeByte(p.step);
         b.writeVarInt(p.targetId);
         Vec3.STREAM_CODEC.encode(b, p.origin);
         Vec3.STREAM_CODEC.encode(b, p.pos);
         b.writeFloat(p.yaw);
         b.writeVarLong(p.tick);
         b.writeVarInt(p.flags);
      },
      b -> new CloverLuckEventPayload(
         b.readVarInt(),
         b.readUtf(80),
         b.readVarLong(),
         b.readUtf(16),
         b.readByte(),
         b.readVarInt(),
         (Vec3)Vec3.STREAM_CODEC.decode(b),
         (Vec3)Vec3.STREAM_CODEC.decode(b),
         b.readFloat(),
         b.readVarLong(),
         b.readVarInt()
      )
   );

   public boolean gloved() {
      return (this.flags & 1) != 0;
   }

   public boolean overcharged() {
      return (this.flags & 2) != 0;
   }

   public boolean rangedCounter() {
      return (this.flags & 4) != 0;
   }

   public Type<CloverLuckEventPayload> type() {
      return TYPE;
   }
}
