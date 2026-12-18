package com.blockclover.economy;

import com.blockclover.appearance.CloverAppearanceRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class RotationRules {
   public static final long DAY_SECONDS = 86400L;
   static final List<String> TIERS = List.of("common", "rare", "epic", "mythical", "royal");

   private RotationRules() {
   }

   public static long dayOf(long epochSeconds) {
      return Math.floorDiv(epochSeconds, 86400L);
   }

   public static int secondsLeft(long day, long epochSeconds) {
      return (int)Math.clamp((day + 1L) * 86400L - epochSeconds, 1L, 172800L);
   }

   private static int rollTier(Map<String, Integer> weights, int roll) {
      int total = 0;

      for (int weight : weights.values()) {
         total += weight;
      }

      int ticket = Integer.remainderUnsigned(roll, total);

      for (int i = 0; i < TIERS.size(); i++) {
         ticket -= weights.getOrDefault(TIERS.get(i), 0);
         if (ticket < 0) {
            return i;
         }
      }

      throw new IllegalArgumentException("An outfit slot needs a positive weight");
   }

   private static String stockedTier(Map<String, Integer> weights, int origin, Map<String, List<String>> stock, List<String> picks) {
      for (int pass = 0; pass < 2; pass++) {
         for (int distance = 0; distance < TIERS.size(); distance++) {
            for (int index : new int[]{origin - distance, origin + distance}) {
               if (index >= 0 && index < TIERS.size()) {
                  String tier = TIERS.get(index);
                  if (pass != 0 || weights.getOrDefault(tier, 0) > 0) {
                     for (String id : stock.get(tier)) {
                        if (!picks.contains(id)) {
                           return tier;
                        }
                     }
                  }
               }
            }
         }
      }

      throw new IllegalStateException("No distinct outfit for this slot");
   }

   private static RotationRules.State turn(
      RotationRules.State at, long day, OutfitShop shop, boolean repair, Map<String, List<String>> stock, Map<String, String> active
   ) {
      int want = Math.min(shop.slots(), active.size());
      List<String> picks = new ArrayList<>(Collections.nCopies(want, null));
      if (repair) {
         for (int i = 0; i < Math.min(want, at.shelf().size()); i++) {
            String id = at.shelf().get(i);
            String tier = active.get(id);
            if (tier != null && !picks.contains(id) && shop.slotWeights().get(i).getOrDefault(tier, 0) > 0) {
               picks.set(i, id);
            }
         }

         if (at.shelf().size() == want && !picks.contains(null)) {
            return at;
         }
      }

      LinkedHashSet<String> shown = new LinkedHashSet<>(at.shown());
      shown.retainAll(active.keySet());
      int base = CloverAppearanceRules.hash32(at.seed(), (int)day);

      for (int ix = 0; ix < want; ix++) {
         if (picks.get(ix) == null) {
            Map<String, Integer> weights = shop.slotWeights().get(ix);
            int rolled = rollTier(weights, CloverAppearanceRules.hash32(base, 2 * ix));
            String tier = stockedTier(weights, rolled, stock, picks);
            List<String> all = stock.get(tier);
            ArrayList<String> available = new ArrayList<>(all);
            available.removeAll(picks);
            if (repair && ix < at.shelf().size() && available.contains(at.shelf().get(ix))) {
               picks.set(ix, at.shelf().get(ix));
            } else {
               ArrayList<String> pool = new ArrayList<>(available);
               pool.removeAll(shown);
               if (pool.isEmpty()) {
                  shown.removeAll(all);
                  pool = available;
               }

               ArrayList<String> fresh = new ArrayList<>(pool);
               fresh.removeAll(at.shelf());
               if (!fresh.isEmpty()) {
                  pool = fresh;
               }

               int index = Integer.remainderUnsigned(CloverAppearanceRules.hash32(base, 2 * ix + 1), pool.size());
               picks.set(ix, pool.get(index));
               shown.add(picks.get(ix));
            }
         }
      }

      RotationRules.State next = new RotationRules.State(at.seed(), day, picks, List.copyOf(shown));
      return next.equals(at) ? at : next;
   }

   public static RotationRules.State advance(RotationRules.State state, long today, OutfitShop shop) {
      Map<String, List<String>> stock = new HashMap<>();
      Map<String, String> active = new HashMap<>();

      for (String tier : TIERS) {
         stock.put(tier, new ArrayList<>());
      }

      for (OutfitShop.Item item : shop.items()) {
         if (!shop.heldBack().contains(item.id()) && !active.containsKey(item.id())) {
            stock.get(item.rarity()).add(item.id());
            active.put(item.id(), item.rarity());
         }
      }

      if (today != state.day() && today != state.day() - 1L) {
         int steps = (int)Math.clamp(today - state.day(), 1L, 365L);

         for (int left = steps - 1; left >= 0; left--) {
            state = turn(state, today - left, shop, false, stock, active);
         }

         return state;
      } else {
         return turn(state, state.day(), shop, true, stock, active);
      }
   }

   public record State(int seed, long day, List<String> shelf, List<String> shown) {
      public State(int seed, long day, List<String> shelf, List<String> shown) {
         shelf = List.copyOf(shelf);
         shown = List.copyOf(shown);
         this.seed = seed;
         this.day = day;
         this.shelf = shelf;
         this.shown = shown;
      }

      public static RotationRules.State before(int seed, long day) {
         return new RotationRules.State(seed, day - 1L, List.of(), List.of());
      }
   }
}
