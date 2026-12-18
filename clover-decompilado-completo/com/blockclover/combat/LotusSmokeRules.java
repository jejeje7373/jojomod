package com.blockclover.combat;

import com.blockclover.magic.CloverLotusKit;
import java.util.List;

final class LotusSmokeRules {
   static final int FREE_EXPIRED = 1;
   static final int FREE_STRUGGLE = 2;
   static final int FREE_CANCEL = 4;
   static final int FREE_OWNER = 5;
   static final int RESIST_TICKS = 20;

   private LotusSmokeRules() {
   }

   private static CloverLotusKit.Page garden() {
      return CloverLotusKit.page("lotus_smoke_garden");
   }

   static int contactLock() {
      return garden().contactLock();
   }

   static long gardenSlowUntil(long tick) {
      return tick + 1L + garden().slowLinger();
   }

   static double slowFactor(long now, long domeUntil, long gardenUntil) {
      double dome = now < domeUntil ? CloverLotusKit.page("lotus_degenerate_kings_smoke_prison").slow() : 0.0;
      double smoke = now < gardenUntil ? garden().slow() : 0.0;
      return 1.0 - Math.max(dome, smoke);
   }

   static List<LotusField> contacts(List<LotusField> included, int id) {
      return included.stream().filter(f -> f.page.contact() && !f.pulsed.containsKey(id)).toList();
   }

   static List<LotusField> hot(List<LotusField> included, long tick) {
      return included.stream().filter(f -> f.closed(tick)).toList();
   }

   static List<LotusField> live(List<LotusField> included, int id, long tick) {
      return hot(included, tick).stream().filter(f -> f.pulsed.getOrDefault(id, 0) < f.page.cap()).toList();
   }

   static int freeCode(int struggles) {
      return struggles > 0 ? 2 : 1;
   }
}
