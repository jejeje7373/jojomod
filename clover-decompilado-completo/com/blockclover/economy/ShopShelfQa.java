package com.blockclover.economy;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;

public final class ShopShelfQa {
   private final ShopShelf saved;
   private final RotationRules.State original;
   private final List<String> first;

   private ShopShelfQa(ShopShelf saved, RotationRules.State today) {
      this.saved = saved;
      this.original = saved.state;
      this.first = today.shelf();
      saved.state = today;
   }

   public List<String> first() {
      return this.first;
   }

   public static ShopShelfQa stage(ServerPlayer player) {
      if (Boolean.getBoolean("blockclover.clientAudit") && "outfit_shop".equals(System.getProperty("blockclover.clientAuditScenario"))) {
         OutfitShop shop = OutfitShop.get();
         long now = ShopShelf.now();
         long day = RotationRules.dayOf(now);
         if (RotationRules.secondsLeft(day, now) <= 300) {
            day++;
         }

         ShopShelf stored = (ShopShelf)player.level().getServer().overworld().getDataStorage().computeIfAbsent(ShopShelf.TYPE);
         List<String> firstTiers = List.of("rare", "epic", "royal");
         RotationRules.State fallback = null;

         for (int seed = 0; seed < 65536; seed++) {
            RotationRules.State today = RotationRules.advance(RotationRules.State.before(seed, day), day, shop);
            if (shop.offers(today.shelf()).stream().map(OutfitShop.Item::rarity).toList().equals(firstTiers)) {
               RotationRules.State tomorrow = RotationRules.advance(today, day + 1L, shop);
               List<OutfitShop.Item> next = shop.offers(tomorrow.shelf());
               if (next.size() == 3 && "common".equals(next.getFirst().rarity()) && "mythical".equals(next.getLast().rarity())) {
                  if ("william_golden_dawn".equals(next.getLast().id())) {
                     return new ShopShelfQa(stored, today);
                  }

                  if (fallback == null || today.shelf().contains("sol_blue_rose")) {
                     fallback = today;
                  }
               }
            }
         }

         if (fallback != null) {
            return new ShopShelfQa(stored, fallback);
         } else {
            throw new IllegalStateException("Could not find two consecutive shelves covering five rarities");
         }
      } else {
         throw new IllegalStateException("Only outfit_shop QA can stage the shop shelf");
      }
   }

   public void nextDay(ServerPlayer player) {
      RotationRules.State first = this.saved.state;
      OutfitShop shop = OutfitShop.get();
      RotationRules.State next = RotationRules.advance(first, first.day() + 1L, shop);
      this.saved.state = new RotationRules.State(next.seed(), first.day(), next.shelf(), next.shown());
      ShopService.sendState(player);
   }

   public void restore() {
      this.saved.state = this.original;
      this.saved.setDirty();
   }
}
