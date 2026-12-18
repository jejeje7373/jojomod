package com.blockclover.trade;

import com.blockclover.BlockClover;
import com.blockclover.loot.RoadTrinkets;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import org.jspecify.annotations.Nullable;

public final class TradePayloads {
   private static final UUID NONE = new UUID(0L, 0L);
   private static final StreamCodec<ByteBuf, String> NAME = ByteBufCodecs.stringUtf8(16);
   private static final StreamCodec<ByteBuf, String> ID = ByteBufCodecs.stringUtf8(64);
   private static final StreamCodec<ByteBuf, String> KEY = ByteBufCodecs.stringUtf8(96);
   private static final StreamCodec<ByteBuf, RoadTrinkets.Owned> PIECE = StreamCodec.composite(
      ID,
      RoadTrinkets.Owned::id,
      ID,
      RoadTrinkets.Owned::base,
      ByteBufCodecs.stringUtf8(16),
      RoadTrinkets.Owned::rarity,
      ByteBufCodecs.BOOL,
      RoadTrinkets.Owned::bound,
      ByteBufCodecs.stringUtf8(256),
      RoadTrinkets.Owned::source,
      RoadTrinkets.Owned::new
   );
   private static final StreamCodec<ByteBuf, TradeRules.Food> FOOD = StreamCodec.composite(
      ID, TradeRules.Food::item, ByteBufCodecs.VAR_INT, TradeRules.Food::count, TradeRules.Food::new
   );
   private static final StreamCodec<ByteBuf, List<RoadTrinkets.Owned>> PIECES = PIECE.apply(ByteBufCodecs.list(8));
   private static final StreamCodec<ByteBuf, List<TradeRules.Food>> FOODS = FOOD.apply(ByteBufCodecs.list(6));

   private TradePayloads() {
   }

   public static enum Action {
      NEARBY,
      REQUEST,
      WITHDRAW,
      ACCEPT_REQUEST,
      DENY_REQUEST,
      ADD_TRINKET,
      REMOVE_TRINKET,
      SET_FOOD,
      SET_YULE,
      LOCK,
      UNLOCK,
      ACCEPT,
      CANCEL,
      CLOSE_MENU;
   }

   public record ActionPayload(int action, UUID target, int version, String item, long amount) implements CustomPacketPayload {
      public static final Type<TradePayloads.ActionPayload> TYPE = new Type(BlockClover.id("trade_action"));
      public static final StreamCodec<ByteBuf, TradePayloads.ActionPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT,
         TradePayloads.ActionPayload::action,
         UUIDUtil.STREAM_CODEC,
         TradePayloads.ActionPayload::target,
         ByteBufCodecs.VAR_INT,
         TradePayloads.ActionPayload::version,
         TradePayloads.ID,
         TradePayloads.ActionPayload::item,
         ByteBufCodecs.VAR_LONG,
         TradePayloads.ActionPayload::amount,
         TradePayloads.ActionPayload::new
      );

      public static TradePayloads.ActionPayload request(TradePayloads.Action a, @Nullable UUID player) {
         return new TradePayloads.ActionPayload(a.ordinal(), player == null ? TradePayloads.NONE : player, 0, "", 0L);
      }

      public static TradePayloads.ActionPayload trade(TradePayloads.Action a, TradePayloads.TradeView seen, String item, long amount) {
         return new TradePayloads.ActionPayload(a.ordinal(), seen.id(), seen.version(), item, amount);
      }

      public Type<TradePayloads.ActionPayload> type() {
         return TYPE;
      }
   }

   public record NearbyPayload(List<TradePayloads.NearbyRow> rows) implements CustomPacketPayload {
      static final int MAX_ROWS = 128;
      public static final Type<TradePayloads.NearbyPayload> TYPE = new Type(BlockClover.id("trade_nearby"));
      public static final StreamCodec<ByteBuf, TradePayloads.NearbyPayload> CODEC = TradePayloads.NearbyRow.CODEC
         .apply(ByteBufCodecs.list(128))
         .map(TradePayloads.NearbyPayload::new, TradePayloads.NearbyPayload::rows);

      public Type<TradePayloads.NearbyPayload> type() {
         return TYPE;
      }
   }

   public record NearbyRow(UUID player, String name, String label, int distance, boolean party, boolean free) {
      static final StreamCodec<ByteBuf, TradePayloads.NearbyRow> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         TradePayloads.NearbyRow::player,
         TradePayloads.NAME,
         TradePayloads.NearbyRow::name,
         TradePayloads.ID,
         TradePayloads.NearbyRow::label,
         ByteBufCodecs.VAR_INT,
         TradePayloads.NearbyRow::distance,
         ByteBufCodecs.BOOL,
         TradePayloads.NearbyRow::party,
         ByteBufCodecs.BOOL,
         TradePayloads.NearbyRow::free,
         TradePayloads.NearbyRow::new
      );
   }

   public record NoticePayload(
      String kind, String key, String name, String reason, TradePayloads.Who who, List<RoadTrinkets.Owned> trinkets, List<TradeRules.Food> food
   ) implements CustomPacketPayload {
      public static final Type<TradePayloads.NoticePayload> TYPE = new Type(BlockClover.id("trade_notice"));
      public static final StreamCodec<ByteBuf, TradePayloads.NoticePayload> CODEC = StreamCodec.composite(
         TradePayloads.NAME,
         TradePayloads.NoticePayload::kind,
         TradePayloads.KEY,
         TradePayloads.NoticePayload::key,
         TradePayloads.NAME,
         TradePayloads.NoticePayload::name,
         TradePayloads.NAME,
         TradePayloads.NoticePayload::reason,
         TradePayloads.Who.CODEC,
         TradePayloads.NoticePayload::who,
         TradePayloads.PIECES,
         TradePayloads.NoticePayload::trinkets,
         TradePayloads.FOODS,
         TradePayloads.NoticePayload::food,
         TradePayloads.NoticePayload::new
      );

      public Type<TradePayloads.NoticePayload> type() {
         return TYPE;
      }
   }

   public record RequestView(UUID player, String name, String label, boolean party, boolean incoming, int ticksLeft) {
      static final StreamCodec<ByteBuf, TradePayloads.RequestView> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         TradePayloads.RequestView::player,
         TradePayloads.NAME,
         TradePayloads.RequestView::name,
         TradePayloads.ID,
         TradePayloads.RequestView::label,
         ByteBufCodecs.BOOL,
         TradePayloads.RequestView::party,
         ByteBufCodecs.BOOL,
         TradePayloads.RequestView::incoming,
         ByteBufCodecs.VAR_INT,
         TradePayloads.RequestView::ticksLeft,
         TradePayloads.RequestView::new
      );
   }

   public record SideView(UUID player, String name, List<RoadTrinkets.Owned> trinkets, List<TradeRules.Food> food, long yule, int flags, List<String> changed) {
      static final int LOCKED = 1;
      static final int ACCEPTED = 2;
      static final StreamCodec<ByteBuf, TradePayloads.SideView> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         TradePayloads.SideView::player,
         TradePayloads.NAME,
         TradePayloads.SideView::name,
         TradePayloads.PIECES,
         TradePayloads.SideView::trinkets,
         TradePayloads.FOODS,
         TradePayloads.SideView::food,
         ByteBufCodecs.VAR_LONG,
         TradePayloads.SideView::yule,
         ByteBufCodecs.VAR_INT,
         TradePayloads.SideView::flags,
         TradePayloads.KEY.apply(ByteBufCodecs.list(32)),
         TradePayloads.SideView::changed,
         TradePayloads.SideView::new
      );

      public boolean locked() {
         return (this.flags & 1) != 0;
      }

      public boolean accepted() {
         return (this.flags & 2) != 0;
      }
   }

   public record StatePayload(List<TradePayloads.RequestView> requests, int askWaitTicks, Optional<TradePayloads.TradeView> trade)
      implements CustomPacketPayload {
      static final int MAX_REQUESTS = 32;
      public static final Type<TradePayloads.StatePayload> TYPE = new Type(BlockClover.id("trade_state"));
      public static final StreamCodec<ByteBuf, TradePayloads.StatePayload> CODEC = StreamCodec.composite(
         TradePayloads.RequestView.CODEC.apply(ByteBufCodecs.list(32)),
         TradePayloads.StatePayload::requests,
         ByteBufCodecs.VAR_INT,
         TradePayloads.StatePayload::askWaitTicks,
         ByteBufCodecs.optional(TradePayloads.TradeView.CODEC),
         TradePayloads.StatePayload::trade,
         TradePayloads.StatePayload::new
      );

      public Type<TradePayloads.StatePayload> type() {
         return TYPE;
      }
   }

   public record TradeView(
      UUID id,
      int version,
      boolean confirm,
      int cooldownTicks,
      TradePayloads.SideView mine,
      TradePayloads.SideView theirs,
      TradePayloads.Undone undone,
      int roomShort
   ) {
      static final StreamCodec<ByteBuf, TradePayloads.TradeView> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         TradePayloads.TradeView::id,
         ByteBufCodecs.VAR_INT,
         TradePayloads.TradeView::version,
         ByteBufCodecs.BOOL,
         TradePayloads.TradeView::confirm,
         ByteBufCodecs.VAR_INT,
         TradePayloads.TradeView::cooldownTicks,
         TradePayloads.SideView.CODEC,
         TradePayloads.TradeView::mine,
         TradePayloads.SideView.CODEC,
         TradePayloads.TradeView::theirs,
         TradePayloads.Undone.CODEC,
         TradePayloads.TradeView::undone,
         ByteBufCodecs.VAR_INT,
         TradePayloads.TradeView::roomShort,
         TradePayloads.TradeView::new
      );
   }

   public record Undone(String what, TradePayloads.Who who, boolean acceptCleared) {
      static final TradePayloads.Undone NOTHING = new TradePayloads.Undone("", TradePayloads.Who.NOBODY, false);
      static final StreamCodec<ByteBuf, TradePayloads.Undone> CODEC = StreamCodec.composite(
         TradePayloads.NAME,
         TradePayloads.Undone::what,
         TradePayloads.Who.CODEC,
         TradePayloads.Undone::who,
         ByteBufCodecs.BOOL,
         TradePayloads.Undone::acceptCleared,
         TradePayloads.Undone::new
      );
   }

   public static enum Who {
      NOBODY,
      YOU,
      PARTNER;

      static final StreamCodec<ByteBuf, TradePayloads.Who> CODEC = ByteBufCodecs.VAR_INT.map(i -> i >= 0 && i < 3 ? values()[i] : NOBODY, Enum::ordinal);
   }
}
