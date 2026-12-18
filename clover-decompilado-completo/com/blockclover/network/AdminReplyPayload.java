package com.blockclover.network;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record AdminReplyPayload(int request, boolean retry, String json) implements CustomPacketPayload {
   public static final int MAX_CHARS = 32000;
   public static final Type<AdminReplyPayload> TYPE = new Type(BlockClover.id("admin_reply"));
   public static final StreamCodec<ByteBuf, AdminReplyPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      AdminReplyPayload::request,
      ByteBufCodecs.BOOL,
      AdminReplyPayload::retry,
      ByteBufCodecs.stringUtf8(32000),
      AdminReplyPayload::json,
      AdminReplyPayload::new
   );

   public Type<AdminReplyPayload> type() {
      return TYPE;
   }
}
