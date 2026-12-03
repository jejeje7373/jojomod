package com.jojo.mod.race;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum RaceType {
   VAMPIRE("vampire", "Vampire"),
   SPIN("spin", "Spin");

   private final String id;
   private final String displayName;

   private RaceType(String id, String displayName) {
      this.id = id;
      this.displayName = displayName;
   }

   public String id() {
      return this.id;
   }

   public String displayName() {
      return this.displayName;
   }

   public static Optional<RaceType> byId(String id) {
      if (id == null) {
         return Optional.empty();
      } else {
         String normalized = id.trim().toLowerCase(Locale.ROOT);
         return Arrays.stream(values()).filter(type -> type.id.equals(normalized)).findFirst();
      }
   }
}
