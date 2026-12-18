package com.blockclover.magic.motion;

import org.jspecify.annotations.Nullable;

public interface SkywardGaleEnv {
   @Nullable
   double[] galeLivePos();

   @Nullable
   double[] galeWakePos();

   @Nullable
   double[] galeAheadPos();

   double galePeakY();

   boolean galeEnded();

   @Nullable
   double[] galeLandingPos();

   double galeTakeoffGroundY();
}
