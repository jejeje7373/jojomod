package com.blockclover.network;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record CastPageReplyPayload(int request) implements CustomPacketPayload {
   public static final Type<CastPageReplyPayload> TYPE = new Type(BlockClover.id("cast_page_reply"));
   public static final StreamCodec<ByteBuf, CastPageReplyPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT
      .map(CastPageReplyPayload::new, CastPageReplyPayload::request);

   public Type<CastPageReplyPayload> type() {
      return TYPE;
   }
}
