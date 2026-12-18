package com.blockclover.magic;

import java.util.ArrayList;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class HeathCrawlTerrain {
   public static final double CLIMB_MAX = 4.0;
   public static final double DROP_MAX = 4.0;
   public static final double SAMPLE = 16.0;

   private HeathCrawlTerrain() {
   }

   public static HeathCrawlTerrain.Blocks of(final Level level) {
      final MutableBlockPos probe = new MutableBlockPos();
      return new HeathCrawlTerrain.Blocks() {
         @Override
         public double top(int bx, int by, int bz, double x, double z) {
            VoxelShape shape = level.getBlockState(probe.set(bx, by, bz)).getCollisionShape(level, probe);
            if (shape.isEmpty()) {
               return Double.NaN;
            } else {
               double h = shape.max(Axis.Y, z - bz, x - bx);
               return Double.isFinite(h) ? h : Double.NaN;
            }
         }

         @Override
         public boolean loaded(int bx, int bz) {
            return level.hasChunk(bx >> 4, bz >> 4);
         }
      };
   }

   public static double surface(HeathCrawlTerrain.Blocks b, int bx, int bz, double x, double z, double y) {
      if (!b.loaded(bx, bz)) {
         return Double.NaN;
      } else {
         int by = (int)Math.floor(y + 0.001);
         double h = b.top(bx, by, bz, x, z);
         if (Double.isFinite(h) && by + h > y + 0.001) {
            double up = by + h;

            while (Double.isFinite(b.top(bx, by + 1, bz, x, z))) {
               up = ++by + b.top(bx, by, bz, x, z);
               if (up - y > 4.01) {
                  return Double.NaN;
               }
            }

            return up - y > 4.01 ? Double.NaN : up;
         } else {
            for (int yy = by; yy >= by - 4 - 1; yy--) {
               double hh = b.top(bx, yy, bz, x, z);
               if (Double.isFinite(hh)) {
                  return y - (yy + hh) > 4.01 ? Double.NaN : yy + hh;
               }
            }

            return Double.NaN;
         }
      }
   }

   public static double[][] profile(HeathCrawlTerrain.Blocks b, double ox, double oz, double groundY, double wx, double wz) {
      ArrayList<double[]> steps = new ArrayList<>();
      double len = Math.hypot(wx, wz);
      if (len > 1.0E-9) {
         wx /= len;
         wz /= len;
         double t = 0.0;
         double prev = 0.0;
         double current = 0.0;
         int bx = (int)Math.floor(ox);
         int bz = (int)Math.floor(oz);
         int sx = wx > 0.0 ? 1 : -1;
         int sz = wz > 0.0 ? 1 : -1;
         double tx = Math.abs(wx) < 1.0E-12 ? Double.POSITIVE_INFINITY : (wx > 0.0 ? bx + 1 - ox : ox - bx) / Math.abs(wx);
         double tz = Math.abs(wz) < 1.0E-12 ? Double.POSITIVE_INFINITY : (wz > 0.0 ? bz + 1 - oz : oz - bz) / Math.abs(wz);

         while (t < 16.0) {
            double exit = Math.min(tx, tz);
            double mid = (t + Math.min(exit, 16.0)) / 2.0;
            double y = surface(b, bx, bz, ox + wx * mid, oz + wz * mid, groundY + prev) - groundY;
            if (t == 0.0 && Math.abs(y) < 0.6) {
               y = 0.0;
            }

            if (y > 4.01 || -y > 4.01) {
               y = Double.NaN;
            }

            if (Double.isNaN(y) != Double.isNaN(current) || Double.isFinite(y) && Math.abs(y - current) > 0.05) {
               steps.add(new double[]{t, y});
               current = y;
            }

            if (Double.isFinite(y)) {
               prev = y;
            }

            t = exit;
            if (tx < tz) {
               tx += 1.0 / Math.abs(wx);
               bx += sx;
            } else {
               tz += 1.0 / Math.abs(wz);
               bz += sz;
            }
         }
      }

      return steps.toArray(new double[0][]);
   }

   public static boolean reaches(double[][] steps, double distance, double radius, double rise) {
      if (!(rise > 4.01) && !(-rise > 4.01)) {
         double near = Math.max(0.0, distance - radius);
         double from = 0.0;
         double y = 0.0;
         boolean on = false;
         int i = 0;

         while (true) {
            double to = i < steps.length ? steps[i][0] : Double.POSITIVE_INFINITY;
            if (to > from) {
               if (from < near && Double.isNaN(y)) {
                  return false;
               }

               if (to >= near && from <= distance && Math.abs(y - rise) <= 0.65) {
                  on = true;
               }
            }

            if (i >= steps.length || steps[i][0] > distance) {
               return on;
            }

            from = Math.max(from, to);
            y = steps[i][1];
            i++;
         }
      } else {
         return false;
      }
   }

   public static boolean reaches(HeathCrawlTerrain.Blocks b, double ox, double oz, double groundY, double x, double z, double floorY, double radius) {
      double dx = x - ox;
      double dz = z - oz;
      double distance = Math.hypot(dx, dz);
      double[][] steps = distance < 1.0E-6 ? new double[0][] : profile(b, ox, oz, groundY, dx, dz);
      return reaches(steps, distance, radius, floorY - groundY);
   }

   public interface Blocks {
      double top(int var1, int var2, int var3, double var4, double var6);

      boolean loaded(int var1, int var2);
   }
}
