package com.blockclover.magic.motion;

import org.jspecify.annotations.Nullable;

public interface BloodthornEnv {
   boolean hasBloodthornState();

   int bloodthornCount();

   @Nullable
   double[] bloodthornRing(int var1);

   double bloodthornCasterGroundY();

   double bloodthornGroundY(double var1, double var3, double var5);
}
