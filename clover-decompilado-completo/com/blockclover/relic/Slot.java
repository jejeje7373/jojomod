package com.blockclover.relic;

import org.jspecify.annotations.Nullable;

public enum Slot {
   GRIMOIRE,
   TOME,
   SCROLL;

   private static final Slot[] ALL = values();

   @Nullable
   public static Slot of(int id) {
      return id >= 0 && id < ALL.length ? ALL[id] : null;
   }

   public boolean relic() {
      return this != GRIMOIRE;
   }
}
