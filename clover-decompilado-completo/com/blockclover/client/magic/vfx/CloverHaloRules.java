package com.blockclover.client.magic.vfx;

public final class CloverHaloRules {
   public static final float DIM_R = 0.04F;
   public static final float DIM_G = 0.12F;
   public static final float DIM_B = 0.08F;
   public static final double WIDE = 3.0;

   private CloverHaloRules() {
   }

   public static CloverHaloRules.Sizes sizes(double radius, double rimWidth, int h, double projY, double distance) {
      double pxPerBlock = 0.5 * h * projY / Math.max(0.5, distance);
      double sigma = Math.max(1.0, Math.min(0.03 * h, radius * pxPerBlock));
      double rim = rimWidth > 0.0 ? Math.max(1.0, Math.min(0.006 * h, rimWidth * pxPerBlock)) : 0.0;
      return new CloverHaloRules.Sizes(pxPerBlock, sigma, rim);
   }

   public static double over(double strength, double near, double wide, double core) {
      return (1.0 - Math.exp(-strength * (1.3 * near + 1.7 * wide))) * (1.0 - 0.8 * core);
   }

   public static double overAlpha(double k) {
      return 0.7 * k;
   }

   public static double rim(double e1, double e2, double e3, double core) {
      return 0.95 * Math.max(smooth01(e1), Math.max(0.7 * smooth01(e2), 0.4 * smooth01(e3))) * (1.0 - smooth01(core));
   }

   static double smooth01(double x) {
      double t = Math.max(0.0, Math.min(1.0, (x - 0.8) / 0.2));
      return t * t * (3.0 - 2.0 * t);
   }

   public static double dimAlpha(double k) {
      return 0.75 * k;
   }

   public static double dimWeight(double intensity, double near, double far, double distance) {
      double k = Math.max(0.0, Math.min(1.0, (distance - near) / Math.max(1.0E-6, far - near)));
      return Math.max(0.0, Math.min(1.0, intensity * (1.0 - k * k * (3.0 - 2.0 * k))));
   }

   public record Sizes(double pxPerBlock, double sigma, double rim) {
   }
}
