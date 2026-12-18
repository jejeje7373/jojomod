package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record CrimsonBloodthornPayload(int caster, long castStart, int count, double[] x, double[] y, double[] z, boolean locked, int hitMask, boolean gone)
   implements CustomPacketPayload {
   public static final Type<CrimsonBloodthornPayload> TYPE = new Type(BlockClover.id("crimson_bloodthorn"));
   public static final StreamCodec<ByteBuf, CrimsonBloodthornPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
      FriendlyByteBuf b = new FriendlyByteBuf(buf);
      b.writeVarInt(p.caster);
      b.writeVarLong(p.castStart);
      int n = Math.clamp((long)p.count, 0, 3);
      int flags = (p.locked ? 1 : 0) | (p.gone ? 2 : 0) | (p.hitMask & 7) << 2 | (n & 3) << 5;
      b.writeByte(flags);

      for (int i = 0; i < n; i++) {
         b.writeDouble(p.x[i]);
         b.writeDouble(p.y[i]);
         b.writeDouble(p.z[i]);
      }
   }, buf -> {
      FriendlyByteBuf b = new FriendlyByteBuf(buf);
      int caster = b.readVarInt();
      long start = b.readVarLong();
      int flags = b.readByte() & 255;
      boolean locked = (flags & 1) != 0;
      boolean gone = (flags & 2) != 0;
      int hitMask = flags >> 2 & 7;
      int n = Math.clamp((long)(flags >> 5 & 3), 0, 3);
      double[] xs = new double[n];
      double[] ys = new double[n];
      double[] zs = new double[n];

      for (int i = 0; i < n; i++) {
         xs[i] = b.readDouble();
         ys[i] = b.readDouble();
         zs[i] = b.readDouble();
      }

      return new CrimsonBloodthornPayload(caster, start, n, xs, ys, zs, locked, hitMask, gone);
   });

   public Type<CrimsonBloodthornPayload> type() {
      return TYPE;
   }
}
