package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.relic.Slot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public record CastStartPayload(int entityId, String moveId, long startTick, Vec3 origin, float yaw, float pitch, Vec3 aim, double groundY, int seed, int slot)
   implements CustomPacketPayload {
   public static final int MAX_MOVE_ID = 64;
   public static final double MAX_AIM_DISTANCE = 18.0;
   public static final Type<CastStartPayload> TYPE = new Type(BlockClover.id("cast_start"));
   public static final StreamCodec<FriendlyByteBuf, CastStartPayload> STREAM_CODEC = CustomPacketPayload.codec(CastStartPayload::write, CastStartPayload::read);

   public CastStartPayload(int entityId, String moveId, long startTick, Vec3 origin, float yaw, float pitch, Vec3 aim, double groundY, int seed, int slot) {
      moveId = moveId == null ? "" : (moveId.length() > 64 ? moveId.substring(0, 64) : moveId);
      startTick = Math.max(0L, startTick);
      origin = CloverCastRules.finite(origin) ? origin : Vec3.ZERO;
      yaw = Mth.wrapDegrees(Float.isFinite(yaw) ? yaw : 0.0F);
      pitch = Mth.clamp(Float.isFinite(pitch) ? pitch : 0.0F, -90.0F, 90.0F);
      double limit = "mimosa_flower_of_truth".equals(moveId) ? 26.0 : (moveId.equals("knight_flash_step") ? 26.0 : 18.0);
      aim = CloverCastRules.clampToRange(origin, CloverCastRules.finite(aim) ? aim : origin, limit);
      groundY = Mth.clamp(CloverCastRules.finiteOr(groundY, aim.y), aim.y - 24.0, aim.y);
      slot = Slot.of(slot) == null ? Slot.GRIMOIRE.ordinal() : slot;
      this.entityId = entityId;
      this.moveId = moveId;
      this.startTick = startTick;
      this.origin = origin;
      this.yaw = yaw;
      this.pitch = pitch;
      this.aim = aim;
      this.groundY = groundY;
      this.seed = seed;
      this.slot = slot;
   }

   public CastStartPayload(int entityId, String moveId, long startTick, Vec3 origin, float yaw, float pitch, Vec3 aim, double groundY, int seed) {
      this(entityId, moveId, startTick, origin, yaw, pitch, aim, groundY, seed, Slot.GRIMOIRE.ordinal());
   }

   private static CastStartPayload read(FriendlyByteBuf buf) {
      return new CastStartPayload(
         buf.readVarInt(),
         buf.readUtf(64),
         buf.readVarLong(),
         readVec(buf),
         buf.readFloat(),
         buf.readFloat(),
         readVec(buf),
         buf.readDouble(),
         buf.readInt(),
         buf.readVarInt()
      );
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entityId);
      buf.writeUtf(this.moveId, 64);
      buf.writeVarLong(this.startTick);
      writeVec(buf, this.origin);
      buf.writeFloat(this.yaw);
      buf.writeFloat(this.pitch);
      writeVec(buf, this.aim);
      buf.writeDouble(this.groundY);
      buf.writeInt(this.seed);
      buf.writeVarInt(this.slot);
   }

   private static Vec3 readVec(FriendlyByteBuf buf) {
      return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
   }

   private static void writeVec(FriendlyByteBuf buf, Vec3 v) {
      buf.writeDouble(v.x);
      buf.writeDouble(v.y);
      buf.writeDouble(v.z);
   }

   public Type<CastStartPayload> type() {
      return TYPE;
   }
}
