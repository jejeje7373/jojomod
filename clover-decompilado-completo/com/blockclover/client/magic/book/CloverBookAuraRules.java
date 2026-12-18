package com.blockclover.client.magic.book;

import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

public final class CloverBookAuraRules {
   static final List<String> ELEMENTS = List.of(
      "fire", "wind", "lightning", "water", "anti_magic", "bronze", "plant", "ice", "smoke", "mineral", "light", "earth", "amber_lightning"
   );
   static final int FIRST_EDITION = 6;
   static final int SMOKE = 8;
   static final int MINERAL = 9;
   static final int LIGHT = 10;
   static final int EARTH = 11;
   static final int AMBER_LIGHTNING = 12;
   private static final Map<String, String> EDITIONS = Map.of(
      "yuno", "wind", "sekke", "bronze", "mimosa", "plant", "heath", "ice", "lotus", "smoke", "mars", "mineral", "knight_light", "light"
   );
   private static final String[] BEATS = new String[]{"open", "flip", "glow", "release", "travel", "impact", "dissipate", "end"};
   private static final double[] STRENGTH = new double[]{0.0, 0.16, 0.45, 0.82, 0.76, 0.55, 0.27, 0.0};

   private CloverBookAuraRules() {
   }

   public static int index(String element) {
      return ELEMENTS.indexOf(element);
   }

   public static String element(int row) {
      return ELEMENTS.get(row);
   }

   public static int field(int index) {
      return index == 12 ? 2 : (index != 10 && index != 11 ? (index >= 6 ? index - 2 : (index == 5 ? 3 : (index == 4 ? 0 : index))) : field(9));
   }

   static int strokes(int index) {
      return switch (index) {
         case -1, 8, 11 -> 0;
         case 0, 7 -> 8;
         case 1, 4 -> 2;
         default -> 4;
         case 6 -> 6;
      };
   }

   public static String edition(String grimoire) {
      return EDITIONS.get(grimoire);
   }

   public static double editionStrength(ToDoubleFunction<String> beat, double tick) {
      double strength = 0.0;

      for (int i = 1; i < BEATS.length; i++) {
         double from = beat.applyAsDouble(BEATS[i - 1]);
         double to = beat.applyAsDouble(BEATS[i]);
         if (tick < from) {
            break;
         }

         double u = to > from ? Math.min(1.0, (tick - from) / (to - from)) : 1.0;
         strength = STRENGTH[i - 1] + (STRENGTH[i] - STRENGTH[i - 1]) * u * u * (3.0 - 2.0 * u);
         if (tick < to) {
            break;
         }
      }

      return strength;
   }
}
