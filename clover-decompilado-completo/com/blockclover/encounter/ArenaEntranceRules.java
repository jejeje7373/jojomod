package com.blockclover.encounter;

import java.util.ArrayList;
import java.util.List;

public final class ArenaEntranceRules {
   private ArenaEntranceRules() {
   }

   public static List<ArenaEntranceRules.Opening> openings(boolean[] walkable, double radius) {
      int count = walkable.length;
      int wall = 0;

      while (wall < count && walkable[wall]) {
         wall++;
      }

      if (count != 0 && wall != count && !(radius <= 0.0)) {
         double step = (Math.PI * 2) / count;
         ArrayList<ArenaEntranceRules.Opening> result = new ArrayList<>();
         int run = 0;

         for (int i = 1; i <= count; i++) {
            if (walkable[(wall + i) % count]) {
               run++;
            } else if (run > 0) {
               double width = run * step * radius;
               if (width >= 1.0) {
                  result.add(new ArenaEntranceRules.Opening((wall + i - (run + 1) * 0.5) * step, width));
               }

               run = 0;
            }
         }

         return List.copyOf(result);
      } else {
         return List.of();
      }
   }

   public static double angleFrom(double from, double to) {
      return Math.atan2(Math.sin(to - from), Math.cos(to - from));
   }

   public record Opening(double angle, double width) {
   }
}
