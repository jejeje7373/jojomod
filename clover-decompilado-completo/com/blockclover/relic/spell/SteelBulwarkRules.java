package com.blockclover.relic.spell;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class SteelBulwarkRules {
   public static final String MOVE = "scroll_steel_bulwark";
   public static final String BROKEN_MOVE = "scroll_steel_bulwark_broken";
   public static final int WINDUP = 20;
   public static final int PLATES = 9;
   public static final double RADIUS = 8.0;
   public static final double DIST = 3.0;
   public static final double PITCH = 1.0;
   public static final double WIDTH = 1.0625;
   public static final double THICK = 0.375;
   public static final double[] HEIGHTS = new double[]{5.5, 5.0, 5.0, 4.5, 4.5};
   public static final int RISE_GAP = 2;
   public static final int RISE_TICKS = 4;
   public static final int HOLD_TICKS = 160;
   public static final int HEALTH = 70;
   public static final int WARN_TICKS = 14;
   public static final int TOPPLE_TICKS = 8;
   public static final double BAND_DEPTH = 3.0;
   public static final float DAMAGE = 10.0F;
   public static final int STEP_UP = 2;
   public static final int MAX_DROP = 3;
   public static final int HEADROOM = 2;
   public static final int MAX_WATER = 1;
   public static final double BODY_RADIUS = 0.3;
   public static final double HIT_BELOW = 1.5;
   public static final double HIT_ABOVE = 3.0;
   private static final int HALF = 4;
   public static final int RELEASE = 20;
   public static final int EXPIRE = 180;
   public static final int WARN = 166;
   public static final int END = 196;

   private SteelBulwarkRules() {
   }

   public static int stepOf(int i) {
      return Math.abs(i - 4);
   }

   public static double heightOf(int i) {
      return HEIGHTS[stepOf(i)];
   }

   public static int rise(int i) {
      return 20 + stepOf(i) * 2;
   }

   public static int stands(int i) {
      return 20 + stepOf(i) * 2 + 4;
   }

   public static int fall(int i) {
      return 180 + stepOf(i) * 2;
   }

   public static int land(int i) {
      return 180 + stepOf(i) * 2 + 8;
   }

   public static List<SteelBulwarkRules.Place> layout(double[] feet, double[] heading) {
      double dx = heading[0];
      double dz = heading[1];
      double rx = -dz;
      double rz = dx;
      double cx = feet[0] + dx * -5.0;
      double cz = feet[1] + dz * -5.0;
      List<SteelBulwarkRules.Place> out = new ArrayList<>(9);

      for (int i = 0; i < 9; i++) {
         double a = (i - 4) * 1.0 / 8.0;
         double c = Math.cos(a);
         double s = Math.sin(a);
         double[] o = new double[]{dx * c + rx * s, dz * c + rz * s};
         out.add(new SteelBulwarkRules.Place(i, stepOf(i), new double[]{cx + 8.0 * o[0], cz + 8.0 * o[1]}, o, new double[]{rx * c - dx * s, rz * c - dz * s}));
      }

      return out;
   }

   @Nullable
   public static Integer groundAt(SteelBulwarkRules.World world, double x, double z, double feetY) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int fy = (int)Math.floor(feetY + 1.0E-6);

      for (int y = fy + 2; y >= fy - 3; y--) {
         if (!world.solid(bx, y, bz) && world.solid(bx, y - 1, bz)) {
            for (int h = 1; h < 2; h++) {
               if (world.solid(bx, y + h, bz)) {
                  return null;
               }
            }

            int wet = 0;

            while (wet <= 1 && world.water(bx, y + wet, bz)) {
               wet++;
            }

            return wet > 1 ? null : y;
         }
      }

      return null;
   }

   public static SteelBulwarkRules.Wall raise(SteelBulwarkRules.World world, double[] feet, double[] heading) {
      List<SteelBulwarkRules.Plate> plates = new ArrayList<>();

      for (SteelBulwarkRules.Place p : layout(new double[]{feet[0], feet[2]}, heading)) {
         Integer y = groundAt(world, p.at[0], p.at[1], feet[1]);
         if (y != null) {
            plates.add(new SteelBulwarkRules.Plate(p.i, p.step, p.at, p.out, p.along, y, heightOf(p.i)));
         }
      }

      return new SteelBulwarkRules.Wall(plates);
   }

   public static SteelBulwarkRules.State plateState(SteelBulwarkRules.Wall wall, int i, int tick) {
      if (wall.plate(i) == null || tick < rise(i)) {
         return SteelBulwarkRules.State.NONE;
      } else if (wall.brokenAt != null && tick >= wall.brokenAt) {
         return SteelBulwarkRules.State.BROKEN;
      } else {
         return tick < stands(i)
            ? SteelBulwarkRules.State.RISING
            : (tick < fall(i) ? SteelBulwarkRules.State.STANDING : (tick < land(i) ? SteelBulwarkRules.State.FALLING : SteelBulwarkRules.State.DOWN));
      }
   }

   private static double[] local(double[] at, double[] out, double[] along, double x, double z) {
      return new double[]{(x - at[0]) * along[0] + (z - at[1]) * along[1], (x - at[0]) * out[0] + (z - at[1]) * out[1]};
   }

   @Nullable
   public static SteelBulwarkRules.Block blocks(SteelBulwarkRules.Wall wall, int tick, double[] from, double[] to) {
      return blocks(wall, tick, from, to, 0.0);
   }

   @Nullable
   public static SteelBulwarkRules.Block blocks(SteelBulwarkRules.Wall wall, int tick, double[] from, double[] to, double radius) {
      SteelBulwarkRules.Block best = null;

      for (SteelBulwarkRules.Plate p : wall.plates) {
         if (plateState(wall, p.i, tick) == SteelBulwarkRules.State.STANDING) {
            double[] a = local(p.at, p.out, p.along, from[0], from[2]);
            double[] c = local(p.at, p.out, p.along, to[0], to[2]);
            double[] lo = new double[]{-0.53125 - radius, -0.1875 - radius, p.y - radius};
            double[] hi = new double[]{0.53125 + radius, 0.1875 + radius, p.y + p.height + radius};
            double[] o = new double[]{a[0], a[1], from[1]};
            double[] d = new double[]{c[0] - a[0], c[1] - a[1], to[1] - from[1]};
            double t0 = 0.0;
            double t1 = 1.0;

            for (int k = 0; k < 3 && t0 <= t1; k++) {
               if (Math.abs(d[k]) < 1.0E-12) {
                  if (o[k] < lo[k] || o[k] > hi[k]) {
                     t0 = 2.0;
                  }
               } else {
                  double u = (lo[k] - o[k]) / d[k];
                  double v = (hi[k] - o[k]) / d[k];
                  t0 = Math.max(t0, Math.min(u, v));
                  t1 = Math.min(t1, Math.max(u, v));
               }
            }

            if (t0 <= t1 && (best == null || t0 < best.t)) {
               best = new SteelBulwarkRules.Block(
                  p.i, t0, new double[]{from[0] + (to[0] - from[0]) * t0, from[1] + (to[1] - from[1]) * t0, from[2] + (to[2] - from[2]) * t0}
               );
            }
         }
      }

      return best;
   }

   public static boolean bodyBlocked(SteelBulwarkRules.Wall wall, int tick, double[] feet, double radius) {
      for (SteelBulwarkRules.Plate p : wall.plates) {
         if (plateState(wall, p.i, tick) == SteelBulwarkRules.State.STANDING && !(feet[1] >= p.y + p.height) && !(feet[1] + 1.8 <= p.y)) {
            double[] uv = local(p.at, p.out, p.along, feet[0], feet[2]);
            if (Math.abs(uv[0]) < 0.53125 + radius && Math.abs(uv[1]) < 0.1875 + radius) {
               return true;
            }
         }
      }

      return false;
   }

   public static SteelBulwarkRules.Struck strike(SteelBulwarkRules.Wall wall, int tick, double amount, boolean ally) {
      if (wall.brokenAt == null && tick < 180 && !ally && amount > 0.0) {
         double absorbed = Math.min(wall.health, amount);
         wall.health -= absorbed;
         if (wall.health <= 0.0) {
            wall.brokenAt = tick;
         }

         return new SteelBulwarkRules.Struck(absorbed, wall.brokenAt != null && wall.brokenAt == tick);
      } else {
         return new SteelBulwarkRules.Struck(0.0, false);
      }
   }

   public static List<SteelBulwarkRules.Strip> bandOf(SteelBulwarkRules.Wall wall) {
      List<SteelBulwarkRules.Strip> out = new ArrayList<>(wall.plates.size());

      for (SteelBulwarkRules.Plate p : wall.plates) {
         out.add(new SteelBulwarkRules.Strip(p.i, p.at, p.out, p.along, p.y, 0.1875, 3.1875, 0.53125));
      }

      return out;
   }

   public static List<SteelBulwarkRules.Strip> warning(SteelBulwarkRules.Wall wall, int tick) {
      if (tick >= 166 && tick <= 196 && (wall.brokenAt == null || tick < wall.brokenAt)) {
         List<SteelBulwarkRules.Strip> out = new ArrayList<>();

         for (SteelBulwarkRules.Strip s : bandOf(wall)) {
            if (tick <= land(s.i)) {
               out.add(s);
            }
         }

         return out;
      } else {
         return List.of();
      }
   }

   public static boolean onStrip(SteelBulwarkRules.Strip strip, double[] feet, double radius) {
      if (!(feet[1] < strip.y - 1.5) && !(feet[1] >= strip.y + 3.0)) {
         double[] uv = local(strip.at, strip.out, strip.along, feet[0], feet[2]);
         return Math.abs(uv[0]) <= strip.half + radius && uv[1] >= strip.near - radius && uv[1] <= strip.far + radius;
      } else {
         return false;
      }
   }

   public static List<SteelBulwarkRules.Hit> toppleHits(
      SteelBulwarkRules.Wall wall, int tick, List<SteelBulwarkRules.Target> targets, Predicate<SteelBulwarkRules.Target> isAlly
   ) {
      List<SteelBulwarkRules.Hit> hits = new ArrayList<>();
      if (wall.brokenAt != null) {
         return hits;
      } else {
         for (SteelBulwarkRules.Strip s : bandOf(wall)) {
            if (land(s.i) == tick) {
               for (SteelBulwarkRules.Target q : targets) {
                  if (!isAlly.test(q) && !wall.struck.contains(q.id) && onStrip(s, q.pos, q.radius)) {
                     wall.struck.add(q.id);
                     hits.add(new SteelBulwarkRules.Hit(q.id, s.i, 10.0F));
                  }
               }
            }
         }

         return hits;
      }
   }

   public record Block(int i, double t, double[] point) {
   }

   public record Hit(Object id, int plate, float damage) {
   }

   public record Place(int i, int step, double[] at, double[] out, double[] along) {
   }

   public record Plate(int i, int step, double[] at, double[] out, double[] along, int y, double height) {
   }

   public static enum State {
      NONE,
      RISING,
      STANDING,
      FALLING,
      DOWN,
      BROKEN;
   }

   public record Strip(int i, double[] at, double[] out, double[] along, int y, double near, double far, double half) {
   }

   public record Struck(double absorbed, boolean broke) {
   }

   public record Target(Object id, double[] pos, double radius) {
   }

   public static final class Wall {
      public final List<SteelBulwarkRules.Plate> plates;
      public double health = 70.0;
      @Nullable
      public Integer brokenAt;
      public final List<Object> struck = new ArrayList<>();

      public Wall(List<SteelBulwarkRules.Plate> plates) {
         this.plates = List.copyOf(plates);
      }

      @Nullable
      public SteelBulwarkRules.Plate plate(int i) {
         for (SteelBulwarkRules.Plate p : this.plates) {
            if (p.i == i) {
               return p;
            }
         }

         return null;
      }
   }

   public interface World {
      boolean solid(int var1, int var2, int var3);

      boolean water(int var1, int var2, int var3);
   }
}
