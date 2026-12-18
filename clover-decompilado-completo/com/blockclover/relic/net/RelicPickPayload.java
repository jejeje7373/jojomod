package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicPickPayload(String pickId, int index) implements CustomPacketPayload {
   public static final int MAX_PICK_ID = 128;
   public static final int MAX_OPTIONS = 3;
   public static final Type<RelicPickPayload> TYPE = new Type(BlockClover.id("relic_pick"));
   public static final StreamCodec<ByteBuf, RelicPickPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(128), RelicPickPayload::pickId, ByteBufCodecs.VAR_INT, RelicPickPayload::index, RelicPickPayload::new
   );

   public boolean validate() {
      return this.pickId != null && !this.pickId.isBlank() && this.pickId.length() <= 128 && this.index >= 0 && this.index < 3;
   }

   public Type<RelicPickPayload> type() {
      return TYPE;
   }
}
