package com.blockclover.magic.motion;

import org.jspecify.annotations.Nullable;

public interface FallingBellEnv {
   @Nullable
   double[] bellSpot();

   @Nullable
   double[] bellHeading();

   double bellSkyHeight();
}
