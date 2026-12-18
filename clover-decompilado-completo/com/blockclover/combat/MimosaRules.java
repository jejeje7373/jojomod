package com.blockclover.combat;

import com.blockclover.magic.CloverMimosaKit;

final class MimosaRules {
   private MimosaRules() {
   }

   static double healPerTick(double maxHealth, double rate, boolean robeBonus, boolean underFire) {
      return adjustHealing(maxHealth * rate / 20.0, robeBonus, underFire);
   }

   static double adjustHealing(double amount, boolean robeBonus, boolean underFire) {
      if (robeBonus) {
         amount *= 1.0 + CloverMimosaKit.page("mimosa_princess_healing_flower_robe").healBonus();
      }

      return underFire ? amount * CloverMimosaKit.underFire().factor() : amount;
   }

   static double payableHeal(double offer, double health, double maxHealth, double cap) {
      return Math.max(0.0, Math.min(offer, Math.min(maxHealth - health, cap)));
   }

   static int bindTicks(long now, long first, long immune) {
      return bindTicks(now, first, immune, 0);
   }

   static int bindTicks(long now, long first, long immune, int extra) {
      CloverMimosaKit.Page p = CloverMimosaKit.page("mimosa_flower_of_truth");
      if (now < immune) {
         return 0;
      } else {
         return repeatBind(now, first, immune) ? (int)Math.round((p.bindTicks() + extra) * p.repeatFactor()) : p.bindTicks() + extra;
      }
   }

   static boolean repeatBind(long now, long first, long immune) {
      return first >= immune && now - first < CloverMimosaKit.page("mimosa_flower_of_truth").repeatWindow();
   }
}
