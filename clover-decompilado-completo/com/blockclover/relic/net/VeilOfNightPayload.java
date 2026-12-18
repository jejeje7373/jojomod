package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record VeilOfNightPayload(int caster, long castStart, double x, double y, double z, boolean gone) implements CustomPacketPayload {
   public static final Type<VeilOfNightPayload> TYPE = new Type(BlockClover.id("veil_of_night"));
   public static final StreamCodec<ByteBuf, VeilOfNightPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
      FriendlyByteBuf b = new FriendlyByteBuf(buf);
      b.writeVarInt(p.caster);
      b.writeVarLong(p.castStart);
      b.writeDouble(p.x);
      b.writeDouble(p.y);
      b.writeDouble(p.z);
      b.writeBoolean(p.gone);
   }, buf -> {
      FriendlyByteBuf b = new FriendlyByteBuf(buf);
      return new VeilOfNightPayload(b.readVarInt(), b.readVarLong(), b.readDouble(), b.readDouble(), b.readDouble(), b.readBoolean());
   });

   public Type<VeilOfNightPayload> type() {
      return TYPE;
   }
}
