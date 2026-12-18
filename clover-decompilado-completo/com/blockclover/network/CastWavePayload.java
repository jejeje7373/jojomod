package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CastWavePayload(int caster, long start, int tell, Vec3 center) implements CustomPacketPayload {
   public static final Type<CastWavePayload> TYPE = new Type(BlockClover.id("cast_wave"));
   public static final StreamCodec<FriendlyByteBuf, CastWavePayload> STREAM_CODEC = CustomPacketPayload.codec((p, buf) -> {
      buf.writeVarInt(p.caster);
      buf.writeVarLong(p.start);
      buf.writeVarInt(p.tell);
      buf.writeDouble(p.center.x);
      buf.writeDouble(p.center.y);
      buf.writeDouble(p.center.z);
   }, buf -> new CastWavePayload(buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())));

   public Type<CastWavePayload> type() {
      return TYPE;
   }
}
