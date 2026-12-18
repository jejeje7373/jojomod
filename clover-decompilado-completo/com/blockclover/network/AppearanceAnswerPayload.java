package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.appearance.Customization;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record AppearanceAnswerPayload(Customization.Answer answer) implements CustomPacketPayload {
   public static final Type<AppearanceAnswerPayload> TYPE = new Type(BlockClover.id("appearance_answer"));
   public static final StreamCodec<ByteBuf, AppearanceAnswerPayload> STREAM_CODEC = ByteBufCodecs.BYTE
      .map(
         b -> new AppearanceAnswerPayload(
            b >= 0 && b < Customization.Answer.values().length ? Customization.Answer.values()[b] : Customization.Answer.REFUSED_BAD
         ),
         p -> (byte)p.answer().ordinal()
      );

   public Type<AppearanceAnswerPayload> type() {
      return TYPE;
   }
}
