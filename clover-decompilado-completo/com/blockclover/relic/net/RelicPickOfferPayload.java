package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import com.blockclover.relic.RelicState;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicPickOfferPayload(String pickId, String dungeon, List<String> relicIds) implements CustomPacketPayload {
   public static final Type<RelicPickOfferPayload> TYPE = new Type(BlockClover.id("relic_pick_offer"));
   public static final StreamCodec<ByteBuf, RelicPickOfferPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(128),
      RelicPickOfferPayload::pickId,
      ByteBufCodecs.stringUtf8(64),
      RelicPickOfferPayload::dungeon,
      ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(3)),
      RelicPickOfferPayload::relicIds,
      RelicPickOfferPayload::new
   );

   public RelicPickOfferPayload(String pickId, String dungeon, List<String> relicIds) {
      relicIds = List.copyOf(relicIds.size() > 3 ? relicIds.subList(0, 3) : relicIds);
      this.pickId = pickId;
      this.dungeon = dungeon;
      this.relicIds = relicIds;
   }

   public static RelicPickOfferPayload of(RelicState.PendingPick pick) {
      return new RelicPickOfferPayload(pick.pickId(), pick.dungeon(), pick.options());
   }

   public Type<RelicPickOfferPayload> type() {
      return TYPE;
   }
}
