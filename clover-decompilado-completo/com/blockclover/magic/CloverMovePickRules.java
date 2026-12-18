package com.blockclover.magic;

import java.util.List;
import java.util.function.IntPredicate;

public final class CloverMovePickRules {
   public static final int MAX_PAGES = 9;
   public static final int PICK_INTERVAL = 2;

   private CloverMovePickRules() {
   }

   public static CloverMovePickRules.Refusal check(boolean alive, boolean spectator, int pages, int page, IntPredicate unlocked, long now, long lastPick) {
      if (!alive) {
         return CloverMovePickRules.Refusal.NOT_ALIVE;
      } else if (spectator) {
         return CloverMovePickRules.Refusal.SPECTATOR;
      } else if (pages < 0) {
         return CloverMovePickRules.Refusal.NO_BOOK;
      } else if (page < 0 || page >= Math.min(pages, 9)) {
         return CloverMovePickRules.Refusal.NO_PAGE;
      } else if (!unlocked.test(page)) {
         return CloverMovePickRules.Refusal.LOCKED;
      } else {
         return lastPick != Long.MIN_VALUE && now >= lastPick && now - lastPick < 2L ? CloverMovePickRules.Refusal.TOO_FAST : CloverMovePickRules.Refusal.NONE;
      }
   }

   public static int page(int picked, int pages, IntPredicate unlocked) {
      int count = Math.min(pages, 9);
      if (picked >= 0 && picked < count && unlocked.test(picked)) {
         return picked;
      } else {
         for (int i = 0; i < count; i++) {
            if (unlocked.test(i)) {
               return i;
            }
         }

         return -1;
      }
   }

   static int migrateMimosa(int saved, List<String> pages) {
      List<String> old = List.of("mimosa_flower_of_truth", "mimosa_healing_flower_touch", "mimosa_magic_flower_guidepost", "mimosa_dream_healing_flower_basket");
      String previous = saved >= 0 && saved < old.size() ? old.get(saved) : old.getFirst();
      int index = pages.indexOf(previous);
      return index < 0 ? saved : index;
   }

   public static enum Refusal {
      NONE,
      NOT_ALIVE,
      SPECTATOR,
      NO_BOOK,
      NO_PAGE,
      LOCKED,
      TOO_FAST;
   }
}
