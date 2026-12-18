package com.blockclover.relic.spell;

import com.blockclover.magic.motion.ScrollVeilOfNightMotion;

public final class VeilOfNightRules {
   public static final String MOVE = "scroll_veil_of_night";
   public static final double RADIUS = 5.0;
   public static final double BLIND_RANGE = 3.0;
   public static final double BOSS_SIGHT_RANGE = 6.0;
   public static final double PROJECTILE_SHARE = 0.5;
   public static final int EMERGE = 12;
   public static final int POUR = 14;
   public static final int RISE = 24;
   public static final int CLOSED = 38;
   public static final int HOLD_TICKS = 120;
   public static final int FALL_TICKS = 16;
   public static final int DRAIN_TICKS = 22;
   public static final int END_TICK = 194;
   public static final double DUSK_FADE_START = 3.5;

   private VeilOfNightRules() {
   }

   public static int fallAt() {
      return 158;
   }

   public static int goneAt() {
      return fallAt() + 8 + 22;
   }

   public static VeilOfNightRules.Phase phase(int tick) {
      if (tick < 14) {
         return VeilOfNightRules.Phase.CAST;
      } else if (tick < 24) {
         return VeilOfNightRules.Phase.POUR;
      } else if (tick < 38) {
         return VeilOfNightRules.Phase.RISE;
      } else if (tick < fallAt()) {
         return VeilOfNightRules.Phase.STAND;
      } else {
         return tick < goneAt() ? VeilOfNightRules.Phase.FALL : VeilOfNightRules.Phase.GONE;
      }
   }

   public static boolean active(int tick) {
      return phase(tick) == VeilOfNightRules.Phase.STAND;
   }

   public static boolean inside(double[] anchor, double[] p) {
      double dx = p[0] - anchor[0];
      double dy = p[1] - anchor[1];
      double dz = p[2] - anchor[2];
      return dx * dx + dy * dy + dz * dz <= 25.0;
   }

   public static double sightRange(double[] anchor, VeilOfNightRules.Viewer viewer, int tick) {
      return viewer.hostile() && active(tick) && inside(anchor, viewer.eye()) ? 3.0 : Double.POSITIVE_INFINITY;
   }

   public static double effectiveSightRange(double[] anchor, VeilOfNightRules.Viewer viewer, int tick) {
      if (!viewer.hostile() || !active(tick) || !inside(anchor, viewer.eye())) {
         return Double.POSITIVE_INFINITY;
      } else if (viewer.armoured()) {
         return Double.POSITIVE_INFINITY;
      } else {
         return viewer.boss() ? 6.0 : 3.0;
      }
   }

   public static boolean sees(double[] anchor, VeilOfNightRules.Viewer viewer, double[] point, int tick) {
      double dx = point[0] - viewer.eye()[0];
      double dy = point[1] - viewer.eye()[1];
      double dz = point[2] - viewer.eye()[2];
      return Math.sqrt(dx * dx + dy * dy + dz * dz) <= sightRange(anchor, viewer, tick);
   }

   public static boolean seesEffective(double[] anchor, VeilOfNightRules.Viewer viewer, double[] point, int tick) {
      double dx = point[0] - viewer.eye()[0];
      double dy = point[1] - viewer.eye()[1];
      double dz = point[2] - viewer.eye()[2];
      return Math.sqrt(dx * dx + dy * dy + dz * dz) <= effectiveSightRange(anchor, viewer, tick);
   }

   public static boolean enters(double[] anchor, double[] a, double[] b) {
      if (inside(anchor, a)) {
         return false;
      } else {
         double dx = b[0] - a[0];
         double dy = b[1] - a[1];
         double dz = b[2] - a[2];
         double fx = a[0] - anchor[0];
         double fy = a[1] - anchor[1];
         double fz = a[2] - anchor[2];
         double len2 = dx * dx + dy * dy + dz * dz;
         if (len2 == 0.0) {
            return false;
         } else {
            double t = Math.clamp(-(fx * dx + fy * dy + fz * dz) / len2, 0.0, 1.0);
            double cx = fx + t * dx;
            double cy = fy + t * dy;
            double cz = fz + t * dz;
            return cx * cx + cy * cy + cz * cz <= 25.0;
         }
      }
   }

   public static VeilOfNightRules.ShotResult stepProjectile(double[] anchor, VeilOfNightRules.Shot shot, double[] from, double[] to, int tick) {
      return shot.hostile() && !shot.cut() && active(tick) && enters(anchor, from, to)
         ? new VeilOfNightRules.ShotResult(shot.damage() * 0.5, true)
         : new VeilOfNightRules.ShotResult(shot.damage(), shot.cut());
   }

   public static double tideReach(double tick) {
      double out = Math.clamp((tick - 14.0) / 10.0, 0.0, 1.0);
      double back = Math.clamp((tick - fallAt() - 8.0) / 22.0, 0.0, 1.0);
      return (1.0 - (1.0 - out) * (1.0 - out)) * (1.0 - back * back);
   }

   public static double wallShare(double tick) {
      return ScrollVeilOfNightMotion.wallShare(tick);
   }

   public static double duskRimDissolve(double distToCentre) {
      if (distToCentre <= 3.5) {
         return 0.0;
      } else if (distToCentre >= 5.0) {
         return 1.0;
      } else {
         double u = (distToCentre - 3.5) / 1.5;
         return u * u * (3.0 - 2.0 * u);
      }
   }

   public static enum Phase {
      CAST,
      POUR,
      RISE,
      STAND,
      FALL,
      GONE;
   }

   public record Shot(double damage, boolean hostile, boolean cut) {
   }

   public record ShotResult(double damage, boolean cut) {
   }

   public record Viewer(boolean hostile, double[] eye, boolean boss, boolean armoured) {
      public Viewer(boolean hostile, double[] eye) {
         this(hostile, eye, false, false);
      }
   }
}
