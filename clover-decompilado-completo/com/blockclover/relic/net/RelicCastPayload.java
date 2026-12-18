package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import com.blockclover.relic.Slot;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicCastPayload(int slot) implements CustomPacketPayload {
   public static final Type<RelicCastPayload> TYPE = new Type(BlockClover.id("relic_cast"));
   public static final StreamCodec<ByteBuf, RelicCastPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(RelicCastPayload::new, RelicCastPayload::slot);

   public Optional<Slot> validate() {
      Slot s = Slot.of(this.slot);
      return s != null && s.relic() ? Optional.of(s) : Optional.empty();
   }

   public Type<RelicCastPayload> type() {
      return TYPE;
   }
}
