package com.blockclover.magic.motion;

import org.jspecify.annotations.Nullable;

public interface MirrorMasqueradeEnv {
   @Nullable
   double[] mirrorCopyPos(int var1);

   double mirrorPortalGroundY(int var1);

   double mirrorOriginGroundY();
}
