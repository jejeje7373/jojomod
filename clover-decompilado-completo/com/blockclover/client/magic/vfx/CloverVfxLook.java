package com.blockclover.client.magic.vfx;

import org.jspecify.annotations.Nullable;

interface CloverVfxLook {
   int GOLD = 1;
   int DARK = 2;
   int ICE = 3;

   default double scale() {
      return 1.0;
   }

   @Nullable
   default double[] pivot() {
      return null;
   }

   default int tint() {
      return 0;
   }

   default double fade() {
      return 0.0;
   }

   default boolean inAir() {
      return false;
   }

   @Nullable
   default float[] cut() {
      return null;
   }
}
