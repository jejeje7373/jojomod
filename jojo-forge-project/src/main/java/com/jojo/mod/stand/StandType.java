package com.jojo.mod.stand;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum StandType {
   THE_WORLD("the_world", "The World"),
   TUSK("tusk", "Tusk");

   private final String id;
   private final String displayName;

   private StandType(String id, String displayName) {
      this.id = id;
      this.displayName = displayName;
   }

   public String id() {
      return this.id;
   }

   public String serializedId() {
      return "jojo:" + this.id;
   }

   public String displayName() {
      return this.displayName;
   }

   public static Optional<StandType> byId(String value) {
      if (value == null) {
         return Optional.empty();
      } else {
         String normalized = value.trim().toLowerCase(Locale.ROOT);
         if (normalized.startsWith("jojo:")) {
            normalized = normalized.substring("jojo:".length());
         }

         String finalId = normalized;
         return Arrays.stream(values()).filter(type -> type.id.equals(finalId)).findFirst();
      }
   }
}
