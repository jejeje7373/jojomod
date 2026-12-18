package com.blockclover.loot;

import com.blockclover.rerolls.RerollRules;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;

final class WorldEventLoot {
   private WorldEventLoot() {
   }

   @Nullable
   static RerollRules.Kind bonus(RandomGenerator rng) {
      if (rng.nextInt(50) != 0) {
         return null;
      } else {
         return switch (rng.nextInt(3)) {
            case 0 -> RerollRules.Kind.GRIMOIRE;
            case 1 -> RerollRules.Kind.RACE;
            default -> RerollRules.Kind.STATUS;
         };
      }
   }

   static String variant(String event) {
      return switch (event) {
         case "hold_point" -> "watchpost_cuff";
         case "witch_raid" -> "broom_knot_charm";
         case "herd_break" -> "drovers_bell_ring";
         case "road_relief" -> "cart_lamp_charm";
         default -> throw new IllegalArgumentException("Unknown world event " + event);
      };
   }

   static WorldEventLoot.Draw draw(String event, int level, long seed) {
      SplittableRandom rng = new SplittableRandom(seed);
      RerollRules.Kind reroll = bonus(rng);
      String edition = rng.nextInt(5) == 0 ? variant(event) : null;
      int rarePercent = level >= 7 ? 3 : (level >= 4 ? 2 : 1);
      String rarity = rng.nextInt(100) < rarePercent ? "rare" : "uncommon";
      return new WorldEventLoot.Draw(level >= 4 ? "major" : "story", rng.nextInt(), edition, rarity, reroll);
   }

   record Draw(String pool, int gearSeed, @Nullable String variant, String rarity, @Nullable RerollRules.Kind reroll) {
   }
}
