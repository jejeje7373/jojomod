package com.blockclover.network;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RerollAnswerPayload(int action, String result, String race, String cls, int held) implements CustomPacketPayload {
   public static final Type<RerollAnswerPayload> TYPE = new Type(BlockClover.id("reroll_answer"));
   public static final StreamCodec<ByteBuf, RerollAnswerPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      RerollAnswerPayload::action,
      ByteBufCodecs.stringUtf8(32),
      RerollAnswerPayload::result,
      ByteBufCodecs.stringUtf8(64),
      RerollAnswerPayload::race,
      ByteBufCodecs.stringUtf8(64),
      RerollAnswerPayload::cls,
      ByteBufCodecs.VAR_INT,
      RerollAnswerPayload::held,
      RerollAnswerPayload::new
   );

   public RerollAnswerPayload(int action, String result, String race, String cls) {
      this(action, result, race, cls, -1);
   }

   public Type<RerollAnswerPayload> type() {
      return TYPE;
   }
}
