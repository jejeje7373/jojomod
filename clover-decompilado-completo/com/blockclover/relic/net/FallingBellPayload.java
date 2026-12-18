package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record FallingBellPayload(
   int caster, long castStart, double x, double y, double z, double headingX, double headingZ, float skyHeight, boolean locked, boolean sunk, boolean gone
) implements CustomPacketPayload {
   public static final Type<FallingBellPayload> TYPE = new Type(BlockClover.id("falling_bell"));
   public static final StreamCodec<ByteBuf, FallingBellPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
      FriendlyByteBuf b = new FriendlyByteBuf(buf);
      b.writeVarInt(p.caster);
      b.writeVarLong(p.castStart);
      b.writeDouble(p.x);
      b.writeDouble(p.y);
      b.writeDouble(p.z);
      b.writeDouble(p.headingX);
      b.writeDouble(p.headingZ);
      b.writeFloat(p.skyHeight);
      int flags = (p.locked ? 1 : 0) | (p.sunk ? 2 : 0) | (p.gone ? 4 : 0);
      b.writeByte(flags);
   }, buf -> {
      FriendlyByteBuf b = new FriendlyByteBuf(buf);
      int caster = b.readVarInt();
      long start = b.readVarLong();
      double x = b.readDouble();
      double y = b.readDouble();
      double z = b.readDouble();
      double hx = b.readDouble();
      double hz = b.readDouble();
      float skyH = b.readFloat();
      int flags = b.readByte();
      return new FallingBellPayload(caster, start, x, y, z, hx, hz, skyH, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
   });

   public Type<FallingBellPayload> type() {
      return TYPE;
   }
}
