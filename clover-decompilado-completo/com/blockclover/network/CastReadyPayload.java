package com.blockclover.network;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record CastReadyPayload(int lock, int ticks) implements CustomPacketPayload {
   public static final int HANDS = 0;
   public static final int DODGE = 1;
   public static final int DODGE_HELD = 2;
   public static final Type<CastReadyPayload> TYPE = new Type(BlockClover.id("cast_ready"));
   public static final StreamCodec<ByteBuf, CastReadyPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, CastReadyPayload::lock, ByteBufCodecs.VAR_INT, CastReadyPayload::ticks, CastReadyPayload::new
   );

   public Type<CastReadyPayload> type() {
      return TYPE;
   }
}
