package com.blockclover.relic.spell;

import java.util.function.IntFunction;

public final class ScrollPlanting {
   private ScrollPlanting() {
   }

   public static ScrollPlanting.Ground drop(ScrollPlanting.Aim p, ScrollPlanting.World world, double[] pos) {
      int x = (int)Math.floor(pos[0]);
      int top = (int)Math.floor(pos[1]);
      int z = (int)Math.floor(pos[2]);

      for (int y = top; y >= top - p.maxDropBlocks(); y--) {
         ScrollPlanting.Cell c = world.cell(x, y, z);
         if (c != ScrollPlanting.Cell.AIR) {
            return new ScrollPlanting.Ground(pos[0], y + 1, pos[2], c == ScrollPlanting.Cell.WATER);
         }
      }

      return null;
   }

   public static ScrollPlanting.Planting plant(ScrollPlanting.Aim p, ScrollPlanting.World world, double[] eye, double[] dir) {
      int n = (int)Math.round(p.rangeBlocks() / p.stepBlocks());
      IntFunction<double[]> point = i -> new double[]{
         eye[0] + dir[0] * i * p.stepBlocks(), eye[1] + dir[1] * i * p.stepBlocks(), eye[2] + dir[2] * i * p.stepBlocks()
      };
      int from = n;

      for (int i = 1; i <= n; i++) {
         double[] q = point.apply(i);
         ScrollPlanting.Cell c = world.cell((int)Math.floor(q[0]), (int)Math.floor(q[1]), (int)Math.floor(q[2]));
         if (c == ScrollPlanting.Cell.SOLID) {
            from = i - 1;
            break;
         }

         if (c == ScrollPlanting.Cell.WATER) {
            from = i;
            break;
         }
      }

      boolean sawWater = false;

      for (int k = from; k >= 0; k--) {
         ScrollPlanting.Ground g = drop(p, world, point.apply(k));
         if (g != null && !g.water()) {
            return new ScrollPlanting.Planting(true, g.x(), g.y(), g.z(), "");
         }

         if (g != null) {
            sawWater = true;
         }
      }

      return new ScrollPlanting.Planting(false, 0.0, 0, 0.0, sawWater ? "only_water" : "no_ground");
   }

   public record Aim(double rangeBlocks, double stepBlocks, int maxDropBlocks) {
   }

   public static enum Cell {
      AIR,
      SOLID,
      WATER;
   }

   public record Ground(double x, int y, double z, boolean water) {
   }

   public record Planting(boolean ok, double x, int y, double z, String reason) {
   }

   @FunctionalInterface
   public interface World {
      ScrollPlanting.Cell cell(int var1, int var2, int var3);
   }
}
