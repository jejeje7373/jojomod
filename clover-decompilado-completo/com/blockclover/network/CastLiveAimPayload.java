package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastRules;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CastLiveAimPayload(int entityId, long startTick, Vec3 goal) implements CustomPacketPayload {
   public static final Type<CastLiveAimPayload> TYPE = new Type(BlockClover.id("cast_live_aim"));
   public static final StreamCodec<FriendlyByteBuf, CastLiveAimPayload> STREAM_CODEC = CustomPacketPayload.codec(
      CastLiveAimPayload::write, CastLiveAimPayload::read
   );

   public CastLiveAimPayload(int entityId, long startTick, Vec3 goal) {
      startTick = Math.max(0L, startTick);
      goal = goal != null && CloverCastRules.finite(goal) ? goal : Vec3.ZERO;
      this.entityId = entityId;
      this.startTick = startTick;
      this.goal = goal;
   }

   private static CastLiveAimPayload read(FriendlyByteBuf buf) {
      return new CastLiveAimPayload(buf.readVarInt(), buf.readVarLong(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entityId);
      buf.writeVarLong(this.startTick);
      buf.writeDouble(this.goal.x);
      buf.writeDouble(this.goal.y);
      buf.writeDouble(this.goal.z);
   }

   public Type<CastLiveAimPayload> type() {
      return TYPE;
   }
}
