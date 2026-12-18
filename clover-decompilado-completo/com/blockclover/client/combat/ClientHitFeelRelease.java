package com.blockclover.client.combat;

public final class ClientHitFeelRelease {
   private static double lastMs = Double.NEGATIVE_INFINITY;

   private ClientHitFeelRelease() {
   }

   public static void fire(double ms) {
      lastMs = ms;
   }

   public static double lastReleaseMs() {
      return lastMs;
   }
}
