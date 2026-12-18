package com.blockclover.loot;

import com.blockclover.BlockClover;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.reward.ScrollRewards;
import com.blockclover.trade.TradeService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

public final class TrinketLoot {
   private TrinketLoot() {
   }

   public static Optional<String> awardChest(ServerPlayer player, String questId) {
      RoadTrinkets.Collection was = RoadTrinkets.of(player);
      String token = UUID.randomUUID().toString();
      RoadTrinkets.Collection next = was.award(LootRules.data(), questId, token, player.level().getGameTime());
      if (next == was) {
         return Optional.empty();
      } else {
         player.setData(CloverAttachments.ROAD_TRINKETS, next);
         BlockClover.LOGGER.info("Loot: {} earned a {} chest for {}", new Object[]{player.getPlainTextName(), next.chests().get(token).pool(), questId});
         return Optional.of(token);
      }
   }

   public static List<RoadTrinkets.Owned> openChest(ServerPlayer player, String token) {
      return claim(player, token).pieces();
   }

   public static List<RoadTrinkets.Owned> openSecret(ServerPlayer player, String pool, String source) {
      if (TradeService.isCommitting(player.getUUID())) {
         return List.of();
      } else {
         LootRules.Data d = LootRules.data();
         if (LootRules.findPool(d, pool) == null) {
            return List.of();
         } else {
            RoadTrinkets.Opened opened = RoadTrinkets.of(player)
               .openDirect(d, pool, source, RoadTrinkets.wearer(player), new LootRules.Rng(player.getRandom().nextInt()), () -> UUID.randomUUID().toString());
            player.setData(CloverAttachments.ROAD_TRINKETS, opened.next());
            BlockClover.LOGGER
               .info(
                  "Loot: {} opened {} ({}): {}",
                  new Object[]{player.getPlainTextName(), source, pool, opened.pieces().stream().map(o -> o.rarity() + " " + o.base()).toList()}
               );
            return opened.pieces();
         }
      }
   }

   static TrinketLoot.Claim claim(ServerPlayer player, String token) {
      if (TradeService.isCommitting(player.getUUID())) {
         return new TrinketLoot.Claim(List.of(), "");
      } else {
         RoadTrinkets.PendingChest pending = RoadTrinkets.of(player).chests().get(token);
         if (pending == null) {
            return new TrinketLoot.Claim(List.of(), "");
         } else if (pending.eventLevel() > 0) {
            return WorldEventRewards.open(player, token, pending);
         } else {
            RoadTrinkets.Opened opened = RoadTrinkets.of(player)
               .open(LootRules.data(), token, RoadTrinkets.wearer(player), new LootRules.Rng(player.getRandom().nextInt()), () -> UUID.randomUUID().toString());
            if (opened == null) {
               return new TrinketLoot.Claim(List.of(), "");
            } else {
               player.setData(CloverAttachments.ROAD_TRINKETS, opened.next());
               String scroll = ScrollRewards.crate(player, pending.pool(), pending.quest());
               return new TrinketLoot.Claim(opened.pieces(), pending.pool(), ScrollRewards.reveal(player, scroll));
            }
         }
      }
   }

   record Claim(List<RoadTrinkets.Owned> pieces, String revealPool, List<LootRevealPayload.Scroll> scrolls) {
      Claim(List<RoadTrinkets.Owned> pieces, String revealPool) {
         this(pieces, revealPool, List.of());
      }
   }
}
