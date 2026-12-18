package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.loot.RoadTrinkets;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record LootRevealPayload(boolean chest, String pool, String quest, List<LootRevealPayload.Piece> pieces, List<LootRevealPayload.Scroll> scrolls)
   implements CustomPacketPayload {
   public static final Type<LootRevealPayload> TYPE = new Type(BlockClover.id("loot_reveal"));
   public static final StreamCodec<ByteBuf, LootRevealPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL,
      LootRevealPayload::chest,
      ByteBufCodecs.stringUtf8(16),
      LootRevealPayload::pool,
      ByteBufCodecs.stringUtf8(64),
      LootRevealPayload::quest,
      LootRevealPayload.Piece.CODEC.apply(ByteBufCodecs.list(8)),
      LootRevealPayload::pieces,
      LootRevealPayload.Scroll.CODEC.apply(ByteBufCodecs.list(4)),
      LootRevealPayload::scrolls,
      LootRevealPayload::new
   );

   public LootRevealPayload(boolean chest, String pool, String quest, List<LootRevealPayload.Piece> pieces, List<LootRevealPayload.Scroll> scrolls) {
      pieces = List.copyOf(pieces);
      scrolls = List.copyOf(scrolls);
      this.chest = chest;
      this.pool = pool;
      this.quest = quest;
      this.pieces = pieces;
      this.scrolls = scrolls;
   }

   public LootRevealPayload(boolean chest, String pool, String quest, List<LootRevealPayload.Piece> pieces) {
      this(chest, pool, quest, pieces, List.of());
   }

   public static LootRevealPayload of(boolean chest, String pool, String quest, List<RoadTrinkets.Owned> added) {
      return of(chest, pool, quest, added, List.of());
   }

   public static LootRevealPayload of(boolean chest, String pool, String quest, List<RoadTrinkets.Owned> added, List<LootRevealPayload.Scroll> scrolls) {
      return new LootRevealPayload(
         chest, pool, quest, added.stream().map(o -> new LootRevealPayload.Piece(o.id(), o.base(), o.rarity(), o.bound())).toList(), scrolls
      );
   }

   public Type<LootRevealPayload> type() {
      return TYPE;
   }

   public record Piece(String id, String base, String rarity, boolean bound) {
      static final StreamCodec<ByteBuf, LootRevealPayload.Piece> CODEC = StreamCodec.composite(
         ByteBufCodecs.stringUtf8(64),
         LootRevealPayload.Piece::id,
         ByteBufCodecs.stringUtf8(64),
         LootRevealPayload.Piece::base,
         ByteBufCodecs.stringUtf8(16),
         LootRevealPayload.Piece::rarity,
         ByteBufCodecs.BOOL,
         LootRevealPayload.Piece::bound,
         LootRevealPayload.Piece::new
      );
   }

   public record Scroll(String id, boolean waiting) {
      static final StreamCodec<ByteBuf, LootRevealPayload.Scroll> CODEC = StreamCodec.composite(
         ByteBufCodecs.stringUtf8(64), LootRevealPayload.Scroll::id, ByteBufCodecs.BOOL, LootRevealPayload.Scroll::waiting, LootRevealPayload.Scroll::new
      );
   }
}
