package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import com.blockclover.relic.RelicState;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicStatePayload(RelicState state, long gameTime, long epochMs) implements CustomPacketPayload {
   public static final Type<RelicStatePayload> TYPE = new Type(BlockClover.id("relic_state"));
   public static final StreamCodec<ByteBuf, RelicStatePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.fromCodec(RelicState.CODEC),
      RelicStatePayload::state,
      ByteBufCodecs.VAR_LONG,
      RelicStatePayload::gameTime,
      ByteBufCodecs.LONG,
      RelicStatePayload::epochMs,
      RelicStatePayload::new
   );

   public Type<RelicStatePayload> type() {
      return TYPE;
   }
}
