package com.blockclover.audio;

public final class CloverLocalAudioRules {
   public static final double STATIONARY_FULL_RADIUS = 4.0;

   private CloverLocalAudioRules() {
   }

   public static boolean isOwner(int localPlayerId, int actorId) {
      return localPlayerId >= 0 && localPlayerId == actorId;
   }

   public static float stationaryFade(double distance, double fullRadius, double maxRange) {
      if (!Double.isFinite(distance) || distance <= fullRadius) {
         return 1.0F;
      } else {
         return Double.isFinite(maxRange) && !(maxRange <= fullRadius) && !(distance >= maxRange)
            ? (float)((maxRange - distance) / (maxRange - fullRadius))
            : 0.0F;
      }
   }
}
