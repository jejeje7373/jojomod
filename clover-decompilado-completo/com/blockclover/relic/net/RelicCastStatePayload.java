package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import com.blockclover.relic.Slot;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicCastStatePayload(boolean active, int slot, String relicId, long startTick, long endTick) implements CustomPacketPayload {
   public static final int MAX_ID = 64;
   public static final RelicCastStatePayload IDLE = new RelicCastStatePayload(false, Slot.GRIMOIRE.ordinal(), "", 0L, 0L);
   public static final Type<RelicCastStatePayload> TYPE = new Type(BlockClover.id("relic_cast_state"));
   public static final StreamCodec<ByteBuf, RelicCastStatePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL,
      RelicCastStatePayload::active,
      ByteBufCodecs.VAR_INT,
      RelicCastStatePayload::slot,
      ByteBufCodecs.stringUtf8(64),
      RelicCastStatePayload::relicId,
      ByteBufCodecs.VAR_LONG,
      RelicCastStatePayload::startTick,
      ByteBufCodecs.VAR_LONG,
      RelicCastStatePayload::endTick,
      RelicCastStatePayload::new
   );

   public RelicCastStatePayload(boolean active, int slot, String relicId, long startTick, long endTick) {
      Slot parsed = Slot.of(slot);
      slot = parsed == null ? Slot.GRIMOIRE.ordinal() : parsed.ordinal();
      relicId = relicId == null ? "" : (relicId.length() > 64 ? relicId.substring(0, 64) : relicId);
      startTick = Math.max(0L, startTick);
      endTick = Math.max(startTick, endTick);
      this.active = active;
      this.slot = slot;
      this.relicId = relicId;
      this.startTick = startTick;
      this.endTick = endTick;
   }

   public static RelicCastStatePayload started(Slot slot, String relicId, long startTick, long endTick) {
      return new RelicCastStatePayload(true, slot.ordinal(), relicId, startTick, endTick);
   }

   public Type<RelicCastStatePayload> type() {
      return TYPE;
   }
}
