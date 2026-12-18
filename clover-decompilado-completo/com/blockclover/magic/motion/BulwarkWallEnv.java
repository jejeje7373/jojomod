package com.blockclover.magic.motion;

import org.jspecify.annotations.Nullable;

public interface BulwarkWallEnv {
   @Nullable
   double[] bulwarkFeet();

   @Nullable
   double[] bulwarkHeading();

   double bulwarkGround(int var1);
}
