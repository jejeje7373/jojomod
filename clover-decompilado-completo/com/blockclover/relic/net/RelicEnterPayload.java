package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicEnterPayload(String placeId, boolean enter) implements CustomPacketPayload {
   public static final int MAX_PLACE_ID = 64;
   public static final Type<RelicEnterPayload> TYPE = new Type(BlockClover.id("relic_enter"));
   public static final StreamCodec<ByteBuf, RelicEnterPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(64), RelicEnterPayload::placeId, ByteBufCodecs.BOOL, RelicEnterPayload::enter, RelicEnterPayload::new
   );

   public static RelicEnterPayload enter(String placeId) {
      return new RelicEnterPayload(placeId, true);
   }

   public static RelicEnterPayload query(String placeId) {
      return new RelicEnterPayload(placeId, false);
   }

   public boolean validate() {
      if (this.placeId != null && !this.placeId.isEmpty() && this.placeId.length() <= 64) {
         for (int i = 0; i < this.placeId.length(); i++) {
            char c = this.placeId.charAt(i);
            if ((c < 'a' || c > 'z') && (c < '0' || c > '9') && c != '_') {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   public Type<RelicEnterPayload> type() {
      return TYPE;
   }
}
