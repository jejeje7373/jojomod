package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record CastTrackingPayload(CastStartPayload cast, boolean releasedEffect) implements CustomPacketPayload {
   public static final Type<CastTrackingPayload> TYPE = new Type(BlockClover.id("cast_tracking"));
   public static final StreamCodec<FriendlyByteBuf, CastTrackingPayload> STREAM_CODEC = StreamCodec.composite(
      CastStartPayload.STREAM_CODEC, CastTrackingPayload::cast, ByteBufCodecs.BOOL, CastTrackingPayload::releasedEffect, CastTrackingPayload::new
   );

   public CastTrackingPayload(CastStartPayload cast) {
      this(cast, false);
   }

   public Type<CastTrackingPayload> type() {
      return TYPE;
   }
}
