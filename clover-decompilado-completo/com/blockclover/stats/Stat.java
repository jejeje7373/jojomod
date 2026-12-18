package com.blockclover.stats;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

public enum Stat {
   BODY,
   POWER,
   CONTROL;

   public String id() {
      return this.name().toLowerCase(Locale.ROOT);
   }

   @Nullable
   public static Stat byId(String id) {
      for (Stat stat : values()) {
         if (stat.id().equals(id)) {
            return stat;
         }
      }

      return null;
   }
}
