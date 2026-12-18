package com.blockclover.appearance;

public final class CharacterEmblemSampling {
   private static final double RETURN_TO_FINER = 1.1;

   private CharacterEmblemSampling() {
   }

   public static double texelPixels(double viewportHeight, double projectionScaleY, double depth, double facing, double modelScale, int density) {
      double pixelsPerBlock = viewportHeight * Math.abs(projectionScaleY) / (2.0 * Math.max(depth, 0.001));
      return pixelsPerBlock * Math.abs(modelScale * facing) / (16 * density);
   }

   public static int pickLevel(double texelPixels, int previous, int levels) {
      int level = Math.clamp((long)previous, 0, levels - 1);

      while (level < levels - 1 && Math.scalb(texelPixels, level) < 1.0) {
         level++;
      }

      while (level > 0 && Math.scalb(texelPixels, level - 1) >= 1.1) {
         level--;
      }

      return level;
   }
}
