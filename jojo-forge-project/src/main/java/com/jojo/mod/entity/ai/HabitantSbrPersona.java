package com.jojo.mod.entity.ai;

import net.minecraft.util.RandomSource;

/**
 * Social Steel Ball Run persona assigned to Habitantes at spawn and persisted in NBT.
 */
public enum HabitantSbrPersona {
   ESPECTADOR("Espectador"),
   PERIODISTA("Periodista"),
   VENDEDOR("Vendedor"),
   APOSTADOR("Apostador");

   private final String displayName;

   HabitantSbrPersona(String displayName) {
      this.displayName = displayName;
   }

   public String getDisplayName() {
      return this.displayName;
   }

   public static HabitantSbrPersona random(RandomSource random) {
      HabitantSbrPersona[] values = values();
      return values[random.nextInt(values.length)];
   }

   public static HabitantSbrPersona byOrdinal(int idx) {
      HabitantSbrPersona[] values = values();
      if (idx < 0 || idx >= values.length) {
         return ESPECTADOR;
      }
      return values[idx];
   }

   public static HabitantSbrPersona byName(String name) {
      if (name == null || name.isEmpty()) {
         return ESPECTADOR;
      }
      for (HabitantSbrPersona persona : values()) {
         if (persona.name().equalsIgnoreCase(name)) {
            return persona;
         }
      }
      return ESPECTADOR;
   }
}
