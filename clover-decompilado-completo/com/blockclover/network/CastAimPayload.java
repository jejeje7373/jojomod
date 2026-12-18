package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastRules;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record CastAimPayload(int entityId, long startTick, float yaw, float pitch, Vec3 aim, double groundY, boolean cancelled, @Nullable Vec3 launchOrigin)
   implements CustomPacketPayload {
   public static final Type<CastAimPayload> TYPE = new Type(BlockClover.id("cast_aim"));
   public static final StreamCodec<FriendlyByteBuf, CastAimPayload> STREAM_CODEC = CustomPacketPayload.codec(CastAimPayload::write, CastAimPayload::read);

   public CastAimPayload(int entityId, long startTick, float yaw, float pitch, Vec3 aim, double groundY, boolean cancelled) {
      this(entityId, startTick, yaw, pitch, aim, groundY, cancelled, null);
   }

   public CastAimPayload(int entityId, long startTick, float yaw, float pitch, Vec3 aim, double groundY, boolean cancelled, @Nullable Vec3 launchOrigin) {
      startTick = Math.max(0L, startTick);
      yaw = Mth.wrapDegrees(Float.isFinite(yaw) ? yaw : 0.0F);
      pitch = Mth.clamp(Float.isFinite(pitch) ? pitch : 0.0F, -90.0F, 90.0F);
      aim = CloverCastRules.finite(aim) ? aim : Vec3.ZERO;
      groundY = Mth.clamp(CloverCastRules.finiteOr(groundY, aim.y), aim.y - 24.0, aim.y);
      this.entityId = entityId;
      this.startTick = startTick;
      this.yaw = yaw;
      this.pitch = pitch;
      this.aim = aim;
      this.groundY = groundY;
      this.cancelled = cancelled;
      this.launchOrigin = launchOrigin;
   }

   public static CastAimPayload cancel(int entityId, long startTick) {
      return new CastAimPayload(entityId, startTick, 0.0F, 0.0F, Vec3.ZERO, 0.0, true);
   }

   public CastStartPayload applyTo(CastStartPayload start) {
      return new CastStartPayload(
         start.entityId(),
         start.moveId(),
         start.startTick(),
         this.launchOrigin == null ? start.origin() : this.launchOrigin,
         this.yaw,
         this.pitch,
         this.aim,
         this.groundY,
         start.seed(),
         start.slot()
      );
   }

   private static CastAimPayload read(FriendlyByteBuf buf) {
      return new CastAimPayload(
         buf.readVarInt(),
         buf.readVarLong(),
         buf.readFloat(),
         buf.readFloat(),
         new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
         buf.readDouble(),
         buf.readBoolean(),
         buf.readBoolean() ? new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()) : null
      );
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entityId);
      buf.writeVarLong(this.startTick);
      buf.writeFloat(this.yaw);
      buf.writeFloat(this.pitch);
      buf.writeDouble(this.aim.x);
      buf.writeDouble(this.aim.y);
      buf.writeDouble(this.aim.z);
      buf.writeDouble(this.groundY);
      buf.writeBoolean(this.cancelled);
      buf.writeBoolean(this.launchOrigin != null);
      if (this.launchOrigin != null) {
         buf.writeDouble(this.launchOrigin.x);
         buf.writeDouble(this.launchOrigin.y);
         buf.writeDouble(this.launchOrigin.z);
      }
   }

   public Type<CastAimPayload> type() {
      return TYPE;
   }
}
