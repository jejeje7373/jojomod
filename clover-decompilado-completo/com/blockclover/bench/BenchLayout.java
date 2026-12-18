package com.blockclover.bench;

import java.util.ArrayList;
import java.util.List;

public final class BenchLayout {
   public static final int PER_ROW = 8;
   public static final double SPACING = 0.86;
   public static final double ROW_GAP = 1.0;
   public static final int MAX_FIGURES = 100;
   public static final int MIN_DISTANCE = 1;
   public static final int MAX_DISTANCE = 64;
   public static final int DEFAULT_DISTANCE = 10;

   private BenchLayout() {
   }

   public static int rows(int figures) {
      return (Math.max(0, figures) + 8 - 1) / 8;
   }

   public static List<BenchLayout.Spot> spots(int figures, double distance, double eyeX, double eyeZ, float viewYaw) {
      int n = Math.max(0, Math.min(100, figures));
      List<BenchLayout.Spot> spots = new ArrayList<>(n);
      double yawRad = Math.toRadians(viewYaw);
      double forwardX = -Math.sin(yawRad);
      double forwardZ = Math.cos(yawRad);
      double sideX = Math.cos(yawRad);
      double sideZ = Math.sin(yawRad);

      for (int row = 0; row * 8 < n; row++) {
         int inRow = Math.min(8, n - row * 8);
         double ahead = distance + row * 1.0;

         for (int i = 0; i < inRow; i++) {
            double side = (i - (inRow - 1) / 2.0) * 0.86;
            double x = eyeX + forwardX * ahead + sideX * side;
            double z = eyeZ + forwardZ * ahead + sideZ * side;
            spots.add(new BenchLayout.Spot(x, z, yawToward(x, z, eyeX, eyeZ), row));
         }
      }

      return spots;
   }

   public static float yawToward(double x, double z, double toX, double toZ) {
      double yaw = Math.toDegrees(Math.atan2(toZ - z, toX - x)) - 90.0;
      yaw = ((yaw + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
      return (float)yaw;
   }

   public record Spot(double x, double z, float yaw, int row) {
   }
}
