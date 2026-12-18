package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import com.blockclover.relic.RelicDefs;
import com.blockclover.relic.Slot;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicEquipPayload(int slot, String id) implements CustomPacketPayload {
   public static final int MAX_ID = 64;
   public static final Type<RelicEquipPayload> TYPE = new Type(BlockClover.id("relic_equip"));
   public static final StreamCodec<ByteBuf, RelicEquipPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, RelicEquipPayload::slot, ByteBufCodecs.stringUtf8(64), RelicEquipPayload::id, RelicEquipPayload::new
   );

   public Optional<Slot> validate() {
      Slot s = Slot.of(this.slot);
      if (s == null || !s.relic() || this.id == null) {
         return Optional.empty();
      } else if (this.id.isEmpty()) {
         return Optional.of(s);
      } else {
         String prefix = s == Slot.TOME ? "tome_" : "scroll_";
         return RelicDefs.snake(this.id) && this.id.startsWith(prefix) ? Optional.of(s) : Optional.empty();
      }
   }

   public Type<RelicEquipPayload> type() {
      return TYPE;
   }
}
