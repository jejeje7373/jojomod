package com.blockclover.client.ui.paint;

import java.util.Map;
import java.util.Objects;

public final class ManaEssenceIcon {
   private static final String GROUP = "mana_essence";
   private static final Map<Character, Integer> PALETTE = CloverUiIcons.palette("mana_essence");
   private static final String[] SMALL = Objects.requireNonNull(CloverUiIcons.get("mana_essence", "15"));
   private static final String[] LARGE = Objects.requireNonNull(CloverUiIcons.get("mana_essence", "31"));

   private ManaEssenceIcon() {
   }

   public static void draw(CloverTexelSurface s, int x, int y, int size) {
      String[] rows = switch (size) {
         case 15 -> SMALL;
         case 31 -> LARGE;
         default -> throw new IllegalArgumentException("Unsupported Mana Essence size " + size);
      };
      s.sprite(x, y, rows, PALETTE);
   }
}
