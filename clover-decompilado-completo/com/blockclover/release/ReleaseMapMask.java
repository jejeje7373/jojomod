package com.blockclover.release;

import java.util.Arrays;
import java.util.List;

public final class ReleaseMapMask {
   private ReleaseMapMask() {
   }

   public static void outside(List<ReleaseRoadmap.Area> areas, double west, double north, double east, double south, ReleaseMapMask.Paint paint) {
      if (west < east && north < south) {
         double x = west;

         while (x < east) {
            double next = east;

            for (ReleaseRoadmap.Area a : areas) {
               if (!(a.north() >= south) && !(a.south() <= north)) {
                  if (a.west() > x) {
                     next = Math.min(next, (double)a.west());
                  } else if (a.east() > x) {
                     next = Math.min(next, (double)a.east());
                  }
               }
            }

            double z = north;

            while (z < south) {
               double openEnd = z;
               double closedEnd = south;

               for (ReleaseRoadmap.Area ax : areas) {
                  if (!(x < ax.west()) && !(x >= ax.east())) {
                     if (ax.north() > z) {
                        closedEnd = Math.min(closedEnd, (double)ax.north());
                     } else {
                        openEnd = Math.max(openEnd, (double)ax.south());
                     }
                  }
               }

               if (openEnd > z) {
                  z = openEnd;
               } else {
                  paint.fill(x, z, next, closedEnd);
                  z = closedEnd;
               }
            }

            x = next;
         }
      }
   }

   public static byte[] chart(List<ReleaseRoadmap.Area> areas, int west, int north, int scale, int width, int height, byte[] colors) {
      int unit = 1 << scale;
      int east = west + width * unit;
      int south = north + height * unit;
      if (ReleaseRoadmap.covers(areas, west, north, east, south)) {
         return colors;
      } else {
         byte[] result = (byte[])colors.clone();
         outside(areas, west, north, east, south, (x, z, x2, z2) -> {
            int x0 = (int)(x - west) / unit;
            int x1 = (int)Math.ceil((x2 - west) / unit);
            int y1 = (int)Math.ceil((z2 - north) / unit);

            for (int row = (int)(z - north) / unit; row < y1; row++) {
               Arrays.fill(result, row * width + x0, row * width + x1, (byte)0);
            }
         });
         return result;
      }
   }

   @FunctionalInterface
   public interface Paint {
      void fill(double var1, double var3, double var5, double var7);
   }
}
