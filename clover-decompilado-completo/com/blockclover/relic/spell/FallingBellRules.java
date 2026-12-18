package com.blockclover.relic.spell;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.IntFunction;
import org.jspecify.annotations.Nullable;

public final class FallingBellRules {
   public static final String MOVE = "scroll_falling_bell";
   public static final double RANGE = 16.0;
   public static final double RADIUS = 2.5;
   public static final float DAMAGE = 16.0F;
   public static final double TOLL_RADIUS = 5.0;
   public static final int STAGGER = 10;
   public static final int IMMUNE = 40;
   public static final int SHADOW_LEAD = 24;
   public static final int LOCK_LEAD = 8;
   public static final int FALL = 18;
   public static final int TOLL_DELAY = 10;
   public static final int TOLL_TELL = 10;
   public static final int STAND = 60;
   public static final int BELL_H = 5;
   public static final double BELL_R = 2.0;
   public static final double SKY_Y = 10.8;
   public static final int EMERGE = 12;
   public static final int IMPACT_AFTER_EMERGE = 32;
   public static final int END_TICK = 161;
   public static final int PROBE_UP = 1;
   public static final int PROBE_DOWN = 8;
   public static final double BACK_STEP = 0.5;
   public static final int BACK_STEPS = 4;
   public static final int WATER_MAX = 2;
   public static final double REACH_UP = 3.0;
   public static final double REACH_DOWN = 1.0;
   public static final double TOLL_UP = 4.0;
   public static final double TOLL_DOWN = 2.0;
   public static final double PUSH_MARGIN = 0.35;
   public static final double MIN_SKY_Y = 0.5;
   private static final double[] PUSH_ANGLES_DEG = new double[]{0.0, 30.0, -30.0, 60.0, -60.0, 90.0, -90.0, 120.0, -120.0, 150.0, -150.0, 180.0};
   public static final FallingBellRules.Blocks STAGGER_BLOCKS = new FallingBellRules.Blocks(true, true, false, false);

   private FallingBellRules() {
   }

   public static FallingBellRules.Timeline timeline(int start) {
      int release = start + 12;
      int impact = release + 32;
      int toll = impact + 10;
      return new FallingBellRules.Timeline(start, release, impact - 24, impact - 8, impact - 18, impact, toll - 10, toll, toll + 10, impact + 60);
   }

   public static double[] clampAim(double[] caster, double[] aim) {
      double dx = aim[0] - caster[0];
      double dz = aim[2] - caster[2];
      double d = Math.hypot(dx, dz);
      double s = d > 16.0 ? 16.0 / d : 1.0;
      return new double[]{caster[0] + dx * s, aim[1], caster[2] + dz * s};
   }

   @Nullable
   public static FallingBellRules.Ground groundAt(FallingBellRules.World cell, double x, double y, double z) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int top = (int)Math.floor(y) + 1;
      int bottom = (int)Math.floor(y) - 8;

      for (int by = top; by >= bottom; by--) {
         if (cell.at(bx, by, bz) == FallingBellRules.Cell.SOLID) {
            boolean free = true;

            for (int k = 1; k <= 5; k++) {
               if (cell.at(bx, by + k, bz) == FallingBellRules.Cell.SOLID) {
                  free = false;
                  break;
               }
            }

            if (free) {
               int water = 0;

               while (water < 8 && cell.at(bx, by + 1 + water, bz) == FallingBellRules.Cell.WATER) {
                  water++;
               }

               return new FallingBellRules.Ground(by + 1, water, false);
            }
         }
      }

      int byx = (int)Math.floor(y) - 1;
      if (cell.at(bx, byx, bz) != FallingBellRules.Cell.WATER) {
         return null;
      } else {
         while (cell.at(bx, byx + 1, bz) == FallingBellRules.Cell.WATER) {
            byx++;
         }

         return new FallingBellRules.Ground(byx + 1, 0, true);
      }
   }

   @Nullable
   public static FallingBellRules.Spot place(FallingBellRules.World cell, double[] caster, double[] aim) {
      double[] a = clampAim(caster, aim);
      double dx = caster[0] - a[0];
      double dz = caster[2] - a[2];
      double d = Math.hypot(dx, dz);
      if (d < 1.0E-12) {
         d = 1.0;
      }

      for (int k = 0; k <= 4; k++) {
         double s = Math.min(d, k * 0.5);
         double x = a[0] + dx / d * s;
         double z = a[2] + dz / d * s;
         FallingBellRules.Ground g = groundAt(cell, x, a[1], z);
         if (g != null) {
            if (k > 0) {
               double s2 = Math.min(d, s + 1.0);
               double x2 = a[0] + dx / d * s2;
               double z2 = a[2] + dz / d * s2;
               FallingBellRules.Ground g2 = groundAt(cell, x2, a[1], z2);
               if (g2 != null) {
                  x = x2;
                  z = z2;
                  g = g2;
               }
            }

            boolean sunk = g.deep() || g.water() > 2;
            double posY = g.deep() ? g.y() : (sunk ? g.y() + g.water() : g.y());
            return new FallingBellRules.Spot(new double[]{x, posY, z}, sunk ? 0 : g.water(), sunk);
         }
      }

      return null;
   }

   public static FallingBellRules.Spot spotAt(
      int tick, FallingBellRules.Timeline tl, FallingBellRules.World cell, double[] caster, IntFunction<double[]> aimAt, @Nullable FallingBellRules.Spot last
   ) {
      double[] a = aimAt.apply(Math.min(tick, tl.lock()));
      FallingBellRules.Spot p = place(cell, caster, a);
      if (p != null) {
         return p;
      } else if (last != null) {
         return last;
      } else {
         double dx = a[0] - caster[0];
         double dz = a[2] - caster[2];
         double d = Math.hypot(dx, dz);
         if (d < 1.0E-12) {
            d = 1.0;
         }

         return new FallingBellRules.Spot(new double[]{caster[0] + 3.0 * dx / d, caster[1], caster[2] + 3.0 * dz / d}, 0, false);
      }
   }

   public static double ceilingSkyHeight(FallingBellRules.World cell, FallingBellRules.Spot spot) {
      int bx = (int)Math.floor(spot.pos[0]);
      int bz = (int)Math.floor(spot.pos[2]);
      int baseY = (int)Math.floor(spot.pos[1]);
      int maxScan = (int)Math.ceil(10.8) + 5 + 1;

      for (int dy = 1; dy <= maxScan; dy++) {
         if (cell.at(bx, baseY + dy, bz) == FallingBellRules.Cell.SOLID) {
            double available = baseY + dy - spot.pos[1] - 5.0 - 0.15;
            return Math.min(10.8, Math.max(0.5, available));
         }
      }

      return 10.8;
   }

   public static List<FallingBellRules.Warning> warnings(int tick, FallingBellRules.Timeline tl, FallingBellRules.Spot spot, String viewerId, String casterId) {
      if (Objects.equals(viewerId, casterId)) {
         return List.of();
      } else {
         List<FallingBellRules.Warning> out = new ArrayList<>(2);
         if (tick >= tl.shadow() && tick < tl.impact()) {
            out.add(new FallingBellRules.Warning("shadow", spot.pos(), 2.5, tick >= tl.lock(), tl.impact() - tick));
         }

         if (tick >= tl.tollRing() && tick < tl.toll()) {
            out.add(new FallingBellRules.Warning("toll", spot.pos(), 5.0, true, tl.toll() - tick));
         }

         return out;
      }
   }

   private static double level(double[] a, double[] b) {
      return Math.hypot(a[0] - b[0], a[2] - b[2]);
   }

   public static boolean defaultCanHarm(FallingBellRules.Body caster, FallingBellRules.Body body) {
      return !Objects.equals(body.id(), caster.id()) && (caster.team() == null || !Objects.equals(caster.team(), body.team()));
   }

   public static boolean inside(FallingBellRules.Spot spot, double[] pos, double radius, double up, double down) {
      double dy = pos[1] - spot.pos[1];
      return level(spot.pos, pos) <= radius + 1.0E-9 && dy <= up + 1.0E-9 && dy >= -down - 1.0E-9;
   }

   public static List<FallingBellRules.ImpactHit> impact(
      FallingBellRules.Spot spot,
      List<FallingBellRules.Body> bodies,
      FallingBellRules.Body caster,
      BiPredicate<FallingBellRules.Body, FallingBellRules.Body> canHarm
   ) {
      double up = 3.0 + (spot.sunk() ? 0 : spot.water());
      List<FallingBellRules.ImpactHit> out = new ArrayList<>();

      for (FallingBellRules.Body b : bodies) {
         if (b.alive() && !Objects.equals(b.id(), caster.id()) && canHarm.test(caster, b) && inside(spot, b.pos(), 2.5, up, 1.0)) {
            out.add(new FallingBellRules.ImpactHit(b.id(), 16.0F, pushOut(spot, b.pos(), caster.pos())));
         }
      }

      return out;
   }

   public static boolean canStagger(boolean boss, boolean armoured, long immuneUntil, long now) {
      return !boss && !armoured && immuneUntil <= now;
   }

   public static List<FallingBellRules.TollHit> toll(
      int tick,
      FallingBellRules.Spot spot,
      List<FallingBellRules.Body> bodies,
      FallingBellRules.Body caster,
      Map<String, Integer> immuneUntil,
      BiPredicate<FallingBellRules.Body, FallingBellRules.Body> canHarm
   ) {
      List<FallingBellRules.TollHit> out = new ArrayList<>();

      for (FallingBellRules.Body b : bodies) {
         if (b.alive() && !Objects.equals(b.id(), caster.id()) && canHarm.test(caster, b) && inside(spot, b.pos(), 5.0, 4.0 + spot.water(), 2.0)) {
            int immune = immuneUntil.getOrDefault(b.id(), -1);
            if (canStagger(b.boss(), b.armoured(), immune, tick)) {
               immuneUntil.put(b.id(), tick + 10 + 40);
               out.add(new FallingBellRules.TollHit(b.id(), 10, tick + 10, STAGGER_BLOCKS));
            }
         }
      }

      return out;
   }

   public static boolean standing(int tick, FallingBellRules.Timeline tl, FallingBellRules.Spot spot) {
      return !spot.sunk() && tick >= tl.impact() && tick < tl.breakTick();
   }

   @Nullable
   public static double[] pushOut(FallingBellRules.Spot spot, double[] pos, double[] toward) {
      double d = level(spot.pos, pos);
      double out = 2.35;
      if (!(d >= out) && !(pos[1] - spot.pos[1] > 5.0) && !(pos[1] - spot.pos[1] < -1.0)) {
         double ux = pos[0] - spot.pos[0];
         double uz = pos[2] - spot.pos[2];
         if (d < 1.0E-6) {
            ux = toward[0] - spot.pos[0];
            uz = toward[2] - spot.pos[2];
         }

         double len = Math.hypot(ux, uz);
         if (len < 1.0E-12) {
            ux = 0.0;
            uz = 1.0;
            len = 1.0;
         }

         return new double[]{spot.pos[0] + ux / len * out, pos[1], spot.pos[2] + uz / len * out};
      } else {
         return null;
      }
   }

   @Nullable
   public static double[] safePushOut(
      FallingBellRules.World cell, FallingBellRules.Spot spot, double[] pos, double[] toward, double bodyHeight, double halfWidth
   ) {
      double[] ideal = pushOut(spot, pos, toward);
      if (ideal == null) {
         return null;
      } else {
         double ux = ideal[0] - spot.pos[0];
         double uz = ideal[2] - spot.pos[2];
         double radius = Math.hypot(ux, uz);
         double baseAngle = Math.atan2(uz, ux);
         double hw = Math.max(0.25, halfWidth);
         int clearance = Math.max(1, (int)Math.ceil(bodyHeight));

         for (double deg : PUSH_ANGLES_DEG) {
            double ang = baseAngle + Math.toRadians(deg);
            double cx = spot.pos[0] + Math.cos(ang) * radius;
            double cz = spot.pos[2] + Math.sin(ang) * radius;
            double safeY = safeStandY(cell, cx, pos[1], cz, clearance, hw);
            if (Double.isFinite(safeY)) {
               return new double[]{cx, safeY, cz};
            }
         }

         if (level(spot.pos, toward) >= radius - 1.0E-6) {
            double fallbackY = safeStandY(cell, toward[0], toward[1], toward[2], clearance, hw);
            if (Double.isFinite(fallbackY)) {
               return new double[]{toward[0], fallbackY, toward[2]};
            }
         }

         return null;
      }
   }

   private static double safeStandY(FallingBellRules.World cell, double x, double refY, double z, int clearance, double hw) {
      int base = (int)Math.floor(refY);

      for (int dy : new int[]{0, 1, -1, -2}) {
         int floorY = base + dy - 1;
         int feetY = base + dy;
         if (cell.at((int)Math.floor(x), floorY, (int)Math.floor(z)) != FallingBellRules.Cell.AIR && boxClear(cell, x, feetY, z, clearance, hw)) {
            return feetY;
         }
      }

      return Double.NaN;
   }

   private static boolean boxClear(FallingBellRules.World cell, double x, int feetY, double z, int clearance, double hw) {
      int minX = (int)Math.floor(x - hw);
      int maxX = (int)Math.floor(x + hw);
      int minZ = (int)Math.floor(z - hw);
      int maxZ = (int)Math.floor(z + hw);

      for (int bx = minX; bx <= maxX; bx++) {
         for (int bz = minZ; bz <= maxZ; bz++) {
            for (int k = 0; k < clearance; k++) {
               if (cell.at(bx, feetY + k, bz) == FallingBellRules.Cell.SOLID) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   public static double contactShot(FallingBellRules.Spot spot, double[] from, double[] to, double extraRadius) {
      double r = 2.0 + Math.max(0.0, extraRadius);
      double ox = from[0] - spot.pos[0];
      double oz = from[2] - spot.pos[2];
      double dx = to[0] - from[0];
      double dz = to[2] - from[2];
      double a = dx * dx + dz * dz;
      double b = 2.0 * (ox * dx + oz * dz);
      double c = ox * ox + oz * oz - r * r;
      double lo = 0.0;
      double hi = 1.0;
      if (a < 1.0E-12) {
         if (c > 0.0) {
            return Double.POSITIVE_INFINITY;
         }
      } else {
         double disc = b * b - 4.0 * a * c;
         if (disc < 0.0) {
            return Double.POSITIVE_INFINITY;
         }

         double s = Math.sqrt(disc);
         lo = Math.max(0.0, (-b - s) / (2.0 * a));
         hi = Math.min(1.0, (-b + s) / (2.0 * a));
         if (lo > hi) {
            return Double.POSITIVE_INFINITY;
         }
      }

      double y0 = from[1] + (to[1] - from[1]) * lo - spot.pos[1];
      double y1 = from[1] + (to[1] - from[1]) * hi - spot.pos[1];
      double minY = -Math.max(0.0, extraRadius);
      double maxY = 5.0 + Math.max(0.0, extraRadius);
      if (!(Math.max(y0, y1) < minY) && !(Math.min(y0, y1) > maxY)) {
         double dy = to[1] - from[1];
         if (!(Math.abs(dy) < 1.0E-12)) {
            double tY0 = (spot.pos[1] + minY - from[1]) / dy;
            double tY1 = (spot.pos[1] + maxY - from[1]) / dy;
            double yLo = Math.min(tY0, tY1);
            double yHi = Math.max(tY0, tY1);
            double hit = Math.max(lo, yLo);
            return hit <= Math.min(hi, yHi) + 1.0E-12 ? Math.clamp(hit, 0.0, 1.0) : Double.POSITIVE_INFINITY;
         } else {
            return y0 >= minY && y0 <= maxY ? lo : Double.POSITIVE_INFINITY;
         }
      } else {
         return Double.POSITIVE_INFINITY;
      }
   }

   public static boolean blocksShot(FallingBellRules.Spot spot, double[] from, double[] to) {
      return Double.isFinite(contactShot(spot, from, to, 0.0));
   }

   public record Blocks(boolean attack, boolean cast, boolean move, boolean dodge) {
   }

   public record Body(String id, double[] pos, @Nullable String team, boolean alive, boolean boss, boolean armoured) {
      public Body(String id, double[] pos, @Nullable String team) {
         this(id, pos, team, true, false, false);
      }

      public Body(String id, double[] pos) {
         this(id, pos, null, true, false, false);
      }
   }

   public static enum Cell {
      AIR,
      SOLID,
      WATER;
   }

   public record Ground(double y, int water, boolean deep) {
   }

   public record ImpactHit(String id, float damage, @Nullable double[] moveTo) {
   }

   public record Spot(double[] pos, int water, boolean sunk) {
      public Spot(double[] pos, int water, boolean sunk) {
         pos = (double[])pos.clone();
         this.pos = pos;
         this.water = water;
         this.sunk = sunk;
      }

      public double[] pos() {
         return (double[])this.pos.clone();
      }
   }

   public record Timeline(int start, int release, int shadow, int lock, int fall, int impact, int tollRing, int toll, int staggerEnd, int breakTick) {
   }

   public record TollHit(String id, int stagger, int until, FallingBellRules.Blocks blocks) {
   }

   public record Warning(String kind, double[] centre, double radius, boolean locked, int hitsIn) {
   }

   @FunctionalInterface
   public interface World {
      FallingBellRules.Cell at(int var1, int var2, int var3);
   }
}
