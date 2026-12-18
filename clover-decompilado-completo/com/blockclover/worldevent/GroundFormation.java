package com.blockclover.worldevent;

public final class GroundFormation {
   public static final int CAP = 10;
   public static final int INTERVAL = 4;
   private static final int GROUPS = 3;
   private static final int[] SIDE = new int[]{-5, 5, -2, 2, 0, -4, 4, -7, 7, 0};
   private static final int[] TRACK = new int[]{-3, 3, -1, 1};
   private static final int[] DEPTH = new int[]{16, 16, 16, 16, 19, 19, 19, 19, 19, 22};

   private GroundFormation() {
   }

   public static int size(int defenders) {
      return defenders <= 0 ? 0 : Math.min(10, 36 - Integer.numberOfLeadingZeros(defenders - 1));
   }

   public static int[] allocate(int[] players, int wave, int defeated) {
      int[] result = new int[players.length];
      int n = Math.min(3, players.length);
      if (n == 0) {
         return result;
      } else {
         int start = players.length > 3 ? ((wave - 1) * 3 + defeated / 3) % players.length : 0;
         int base = Math.min(4, 10 / n);

         for (int i = 0; i < n; i++) {
            result[(start + i) % players.length] = base;
         }

         for (int left = 10 - base * n; left > 0; left--) {
            int best = -1;
            int largestGap = 0;

            for (int i = 0; i < n; i++) {
               int p = (start + i) % players.length;
               int gap = size(players[p]) - result[p];
               if (gap > largestGap || best >= 0 && gap == largestGap && result[p] < result[best]) {
                  best = p;
                  largestGap = gap;
               }
            }

            if (best < 0) {
               break;
            }

            result[best]++;
         }

         return result;
      }
   }

   public static GroundFormation.Offset approach(int bearing, int slot, boolean narrow) {
      double angle = Math.toRadians(bearing);
      double c = Math.cos(angle);
      double s = Math.sin(angle);
      int side = narrow ? TRACK[slot % TRACK.length] : SIDE[slot];
      int depth = narrow ? 16 + 3 * (slot / 4) : DEPTH[slot];
      return new GroundFormation.Offset((int)Math.round(c * depth - s * side), (int)Math.round(s * depth + c * side));
   }

   public record Offset(int x, int z) {
   }
}
