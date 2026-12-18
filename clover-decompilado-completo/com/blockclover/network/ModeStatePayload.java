package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastRules;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public record ModeStatePayload(
   int entityId, String moveId, long startTick, long endTick, Vec3 origin, float yaw, double groundY, Vec3 endOrigin, float endYaw, double endGroundY, int seed
) implements CustomPacketPayload {
   public static final int MAX_MOVE_ID = 64;
   public static final long HELD = Long.MAX_VALUE;
   public static final Type<ModeStatePayload> TYPE = new Type(BlockClover.id("mode_state"));
   public static final StreamCodec<FriendlyByteBuf, ModeStatePayload> STREAM_CODEC = CustomPacketPayload.codec(ModeStatePayload::write, ModeStatePayload::read);

   public ModeStatePayload(
      int entityId,
      String moveId,
      long startTick,
      long endTick,
      Vec3 origin,
      float yaw,
      double groundY,
      Vec3 endOrigin,
      float endYaw,
      double endGroundY,
      int seed
   ) {
      moveId = moveId == null ? "" : (moveId.length() > 64 ? moveId.substring(0, 64) : moveId);
      startTick = Math.max(0L, startTick);
      endTick = Math.max(startTick - 1L, endTick);
      origin = CloverCastRules.finite(origin) ? origin : Vec3.ZERO;
      yaw = Mth.wrapDegrees(Float.isFinite(yaw) ? yaw : 0.0F);
      groundY = ground(origin, groundY);
      endOrigin = endOrigin != null && CloverCastRules.finite(endOrigin) ? endOrigin : origin;
      endYaw = Mth.wrapDegrees(Float.isFinite(endYaw) ? endYaw : yaw);
      endGroundY = ground(endOrigin, endGroundY);
      this.entityId = entityId;
      this.moveId = moveId;
      this.startTick = startTick;
      this.endTick = endTick;
      this.origin = origin;
      this.yaw = yaw;
      this.groundY = groundY;
      this.endOrigin = endOrigin;
      this.endYaw = endYaw;
      this.endGroundY = endGroundY;
      this.seed = seed;
   }

   public static ModeStatePayload start(int entityId, String moveId, long startTick, Vec3 origin, float yaw, double groundY, int seed) {
      return new ModeStatePayload(entityId, moveId, startTick, Long.MAX_VALUE, origin, yaw, groundY, origin, yaw, groundY, seed);
   }

   public ModeStatePayload ended(long endTick, Vec3 endOrigin, float endYaw, double endGroundY) {
      return new ModeStatePayload(
         this.entityId, this.moveId, this.startTick, endTick, this.origin, this.yaw, this.groundY, endOrigin, endYaw, endGroundY, this.seed
      );
   }

   public ModeStatePayload stop() {
      return new ModeStatePayload(
         this.entityId,
         this.moveId,
         this.startTick,
         this.startTick - 1L,
         this.origin,
         this.yaw,
         this.groundY,
         this.endOrigin,
         this.endYaw,
         this.endGroundY,
         this.seed
      );
   }

   public boolean held() {
      return this.endTick == Long.MAX_VALUE;
   }

   public boolean stopped() {
      return this.endTick < this.startTick;
   }

   private static double ground(Vec3 feet, double groundY) {
      return Mth.clamp(CloverCastRules.finiteOr(groundY, feet.y), feet.y - 24.0, feet.y);
   }

   private static ModeStatePayload read(FriendlyByteBuf buf) {
      return new ModeStatePayload(
         buf.readVarInt(),
         buf.readUtf(64),
         buf.readVarLong(),
         buf.readLong(),
         readVec(buf),
         buf.readFloat(),
         buf.readDouble(),
         readVec(buf),
         buf.readFloat(),
         buf.readDouble(),
         buf.readInt()
      );
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entityId);
      buf.writeUtf(this.moveId, 64);
      buf.writeVarLong(this.startTick);
      buf.writeLong(this.endTick);
      writeVec(buf, this.origin);
      buf.writeFloat(this.yaw);
      buf.writeDouble(this.groundY);
      writeVec(buf, this.endOrigin);
      buf.writeFloat(this.endYaw);
      buf.writeDouble(this.endGroundY);
      buf.writeInt(this.seed);
   }

   private static Vec3 readVec(FriendlyByteBuf buf) {
      return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
   }

   private static void writeVec(FriendlyByteBuf buf, Vec3 v) {
      buf.writeDouble(v.x);
      buf.writeDouble(v.y);
      buf.writeDouble(v.z);
   }

   public Type<ModeStatePayload> type() {
      return TYPE;
   }
}
