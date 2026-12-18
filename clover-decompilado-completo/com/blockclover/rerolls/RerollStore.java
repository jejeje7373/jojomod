package com.blockclover.rerolls;

import com.blockclover.economy.ShopService;
import com.blockclover.economy.WalletState;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class RerollStore {
   private static final String RESOURCE = "/blockclover/reroll_store.json";
   private static final Map<String, Integer> PRICES = load();

   private RerollStore() {
   }

   static void validate() {
      if (!PRICES.keySet().equals(Set.of("grimoire_reroll", "race_reroll", "status_reroll", "bag", "slot"))) {
         throw new IllegalStateException("Unexpected product list in /blockclover/reroll_store.json");
      }
   }

   private static Map<String, Integer> load() {
      try {
         Map var9;
         try (InputStream in = RerollStore.class.getResourceAsStream("/blockclover/reroll_store.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/reroll_store.json");
            }

            JsonObject table = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, Integer> prices = new HashMap<>();

            for (Entry<String, JsonElement> entry : table.entrySet()) {
               int price = entry.getValue().getAsBigDecimal().intValueExact();
               if (price <= 0) {
                  throw new IllegalStateException("Invalid price for " + entry.getKey());
               }

               prices.put(entry.getKey(), price);
            }

            var9 = Map.copyOf(prices);
         }

         return var9;
      } catch (IOException var8) {
         throw new IllegalStateException("Cannot read /blockclover/reroll_store.json", var8);
      }
   }

   public static int price(String id) {
      return PRICES.getOrDefault(id, 0);
   }

   static RerollStore.Purchase buy(
      ShopService.RequestLimit limit, int tick, boolean ready, RerollState state, WalletState wallet, String id, int seenPrice, long time
   ) {
      ShopService.BuyGate gate = limit.beginBuy(tick, ready);
      if (gate != ShopService.BuyGate.ALLOW) {
         return new RerollStore.Purchase(gate == ShopService.BuyGate.BUSY ? RerollRules.Result.BUSY : null, state, wallet);
      } else {
         int cost = price(id);
         if (cost > 0 && seenPrice == cost) {
            RerollState next;
            switch (id) {
               case "grimoire_reroll":
                  next = RerollRules.give(state, RerollRules.Kind.GRIMOIRE, 1);
                  break;
               case "race_reroll":
                  next = RerollRules.give(state, RerollRules.Kind.RACE, 1);
                  break;
               case "status_reroll":
                  next = RerollRules.give(state, RerollRules.Kind.STATUS, 1);
                  break;
               case "bag":
                  next = RerollRules.withBag(state, true);
                  break;
               case "slot":
                  if (!state.bag()) {
                     return new RerollStore.Purchase(RerollRules.Result.BAG_REQUIRED, state, wallet);
                  }

                  next = RerollRules.withSlots(state, state.slots() + 1);
                  break;
               default:
                  return new RerollStore.Purchase(RerollRules.Result.PRICE_CHANGED, state, wallet);
            }

            if (next.equals(state)) {
               return new RerollStore.Purchase(RerollRules.Result.LIMIT, state, wallet);
            } else {
               return wallet.premium() < cost
                  ? new RerollStore.Purchase(RerollRules.Result.INSUFFICIENT, state, wallet)
                  : new RerollStore.Purchase(RerollRules.Result.OK, next, wallet.charged(id, cost, time));
            }
         } else {
            return new RerollStore.Purchase(RerollRules.Result.PRICE_CHANGED, state, wallet);
         }
      }
   }

   record Purchase(@Nullable RerollRules.Result answer, RerollState state, WalletState wallet) {
   }
}
