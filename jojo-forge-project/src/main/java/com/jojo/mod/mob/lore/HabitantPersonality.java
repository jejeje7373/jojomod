package com.jojo.mod.mob.lore;

import java.util.Locale;
import javax.annotation.Nullable;

/**
 * Temperament category for procedural Habitante lore profiles.
 */
public enum HabitantPersonality {
   AMIGABLE("Amigable", 0xFF7AD96E),
   NEUTRAL("Neutral", 0xFF8FB8D8),
   ANTIPATICO("Antipático", 0xFFE57368);

   private final String displayName;
   private final int badgeColor;

   HabitantPersonality(String displayName, int badgeColor) {
      this.displayName = displayName;
      this.badgeColor = badgeColor;
   }

   public String displayName() {
      return this.displayName;
   }

   public int badgeColor() {
      return this.badgeColor;
   }

   public static HabitantPersonality byName(@Nullable String name) {
      if (name == null || name.isBlank()) {
         return NEUTRAL;
      }
      String norm = name.trim().toUpperCase(Locale.ROOT);
      for (HabitantPersonality p : values()) {
         if (p.name().equals(norm)) {
            return p;
         }
      }
      return NEUTRAL;
   }
}
