package com.blockclover.combat;

import com.blockclover.magic.CloverGrimoires;
import org.jspecify.annotations.Nullable;

public final class HitFeelSoundRules {
   private HitFeelSoundRules() {
   }

   public static String event(String layer) {
      int cut = layer.indexOf(95);
      return "hitfeel." + (cut < 0 ? layer : layer.substring(0, cut) + "." + layer.substring(cut + 1));
   }

   @Nullable
   public static String releaseBeat(HitFeelRules.Data d, String move) {
      HitFeelRules.Row row = d.row(move);
      boolean on = row != null && row.release() != null ? row.release() : d.defaults().release();
      if (!on) {
         return null;
      } else {
         return row != null && row.releaseBeat() != null ? row.releaseBeat() : d.defaults().releaseBeat();
      }
   }

   public static int beatTick(CloverGrimoires.Move move, String beat) {
      return switch (beat) {
         case "flip" -> move.flipTick();
         case "glow" -> move.glowTick();
         case "release" -> move.releaseTick();
         case "travel" -> move.launchTick();
         case "impact" -> move.impactTick();
         case "dissipate" -> move.dissipateTick();
         case "end" -> move.endTick();
         default -> -1;
      };
   }
}
