package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastRules;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public record ComboStepPayload(int entityId, String comboId, int step, long startTick, Vec3 origin, float yaw) implements CustomPacketPayload {
   private static final int MAX_ID = 64;
   public static final Type<ComboStepPayload> TYPE = new Type(BlockClover.id("combo_step"));
   public static final StreamCodec<FriendlyByteBuf, ComboStepPayload> STREAM_CODEC = CustomPacketPayload.codec(ComboStepPayload::write, ComboStepPayload::read);

   public ComboStepPayload(int entityId, String comboId, int step, long startTick, Vec3 origin, float yaw) {
      origin = CloverCastRules.finite(origin) ? origin : Vec3.ZERO;
      yaw = Mth.wrapDegrees(Float.isFinite(yaw) ? yaw : 0.0F);
      this.entityId = entityId;
      this.comboId = comboId;
      this.step = step;
      this.startTick = startTick;
      this.origin = origin;
      this.yaw = yaw;
   }

   public static ComboStepPayload stop(int entityId, String comboId, long tick) {
      return new ComboStepPayload(entityId, comboId, -1, tick, Vec3.ZERO, 0.0F);
   }

   private static ComboStepPayload read(FriendlyByteBuf buf) {
      return new ComboStepPayload(
         buf.readVarInt(), buf.readUtf(64), buf.readByte(), buf.readVarLong(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat()
      );
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entityId);
      buf.writeUtf(this.comboId, 64);
      buf.writeByte(this.step);
      buf.writeVarLong(this.startTick);
      buf.writeDouble(this.origin.x);
      buf.writeDouble(this.origin.y);
      buf.writeDouble(this.origin.z);
      buf.writeFloat(this.yaw);
   }

   public Type<ComboStepPayload> type() {
      return TYPE;
   }
}
