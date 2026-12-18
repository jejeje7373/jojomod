package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CloverHeathEventPayload(
   int casterId, String move, long start, String event, int step, int targetId, Vec3 origin, Vec3 pos, float yaw, long tick, double value
) implements CustomPacketPayload {
   public static final Type<CloverHeathEventPayload> TYPE = new Type(BlockClover.id("heath_event"));
   public static final StreamCodec<FriendlyByteBuf, CloverHeathEventPayload> CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeVarInt(p.casterId);
         b.writeUtf(p.move, 80);
         b.writeVarLong(p.start);
         b.writeUtf(p.event, 24);
         b.writeVarInt(p.step);
         b.writeVarInt(p.targetId);
         Vec3.STREAM_CODEC.encode(b, p.origin);
         Vec3.STREAM_CODEC.encode(b, p.pos);
         b.writeFloat(p.yaw);
         b.writeVarLong(p.tick);
         b.writeDouble(p.value);
      },
      b -> new CloverHeathEventPayload(
         b.readVarInt(),
         b.readUtf(80),
         b.readVarLong(),
         b.readUtf(24),
         b.readVarInt(),
         b.readVarInt(),
         (Vec3)Vec3.STREAM_CODEC.decode(b),
         (Vec3)Vec3.STREAM_CODEC.decode(b),
         b.readFloat(),
         b.readVarLong(),
         b.readDouble()
      )
   );

   public Type<CloverHeathEventPayload> type() {
      return TYPE;
   }
}
