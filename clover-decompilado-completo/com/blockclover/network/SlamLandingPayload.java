package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record SlamLandingPayload(CastStartPayload cast, long tick, Vec3 feet) implements CustomPacketPayload {
   public static final Type<SlamLandingPayload> TYPE = new Type(BlockClover.id("slam_landing"));
   public static final StreamCodec<FriendlyByteBuf, SlamLandingPayload> CODEC = CustomPacketPayload.codec(
      (landing, buf) -> {
         CastStartPayload.STREAM_CODEC.encode(buf, landing.cast);
         buf.writeVarLong(landing.tick);
         buf.writeDouble(landing.feet.x);
         buf.writeDouble(landing.feet.y);
         buf.writeDouble(landing.feet.z);
      },
      buf -> new SlamLandingPayload(
         (CastStartPayload)CastStartPayload.STREAM_CODEC.decode(buf), buf.readVarLong(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())
      )
   );

   public Type<SlamLandingPayload> type() {
      return TYPE;
   }
}
