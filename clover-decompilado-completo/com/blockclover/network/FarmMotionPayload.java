package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record FarmMotionPayload(int entityId, String site, String crop, String task, int step, int rotation, long startTick, int ticks)
   implements CustomPacketPayload {
   public static final Type<FarmMotionPayload> TYPE = new Type(BlockClover.id("farm_motion"));
   public static final StreamCodec<FriendlyByteBuf, FarmMotionPayload> STREAM_CODEC = CustomPacketPayload.codec(
      FarmMotionPayload::write, FarmMotionPayload::read
   );

   private static FarmMotionPayload read(FriendlyByteBuf buf) {
      return new FarmMotionPayload(
         buf.readVarInt(), buf.readUtf(24), buf.readUtf(48), buf.readUtf(16), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarInt()
      );
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entityId);
      buf.writeUtf(this.site, 24);
      buf.writeUtf(this.crop, 48);
      buf.writeUtf(this.task, 16);
      buf.writeVarInt(this.step);
      buf.writeVarInt(this.rotation);
      buf.writeVarLong(this.startTick);
      buf.writeVarInt(this.ticks);
   }

   public Type<FarmMotionPayload> type() {
      return TYPE;
   }
}
