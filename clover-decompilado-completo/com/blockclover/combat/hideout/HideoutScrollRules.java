package com.blockclover.combat.hideout;

import com.blockclover.relic.spell.FallingBellRules;
import org.jspecify.annotations.Nullable;

public final class HideoutScrollRules {
   private static final int METEOR_WARNING = 32;
   private static final int BELL_WARNING = FallingBellRules.timeline(0).shadow();

   private HideoutScrollRules() {
   }

   public static boolean usesScroll(@Nullable String kit, String move) {
      return "kiln_mother".equals(kit) && ("scroll_crimson_meteor".equals(move) || "scroll_ember_ash_storm".equals(move))
         || "bell_colossus".equals(kit) && ("scroll_falling_bell".equals(move) || "scroll_murmuration".equals(move) || "scroll_requiem_of_echoes".equals(move));
   }

   public static int aimLock(@Nullable String kit, String move, int fallback) {
      if ("kiln_mother".equals(kit) && "scroll_crimson_meteor".equals(move)) {
         return 32;
      } else {
         return "bell_colossus".equals(kit) && "scroll_falling_bell".equals(move) ? BELL_WARNING : fallback;
      }
   }

   public static double power(@Nullable String kit, String move) {
      return usesScroll(kit, move) ? 0.85 : 1.0;
   }
}
