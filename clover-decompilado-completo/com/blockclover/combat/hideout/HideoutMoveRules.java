package com.blockclover.combat.hideout;

public final class HideoutMoveRules {
   public static final double WALK_BLOCKS_PER_SECOND = 4.317;
   public static final int TPS = 20;
   public static final double FLAME_VENT_REACH = 4.0;
   public static final double FLAME_VENT_HALF_DEG = 20.0;
   public static final int FLAME_VENT_TELL = 8;
   public static final int FLAME_VENT_FROM = 9;
   public static final int FLAME_VENT_TO = 28;
   public static final int FLAME_VENT_EVERY = 5;
   public static final float FLAME_VENT_DAMAGE = 1.0F;
   public static final double EMBER_SPIT_SPEED = 0.6;
   public static final double EMBER_SPIT_RANGE = 12.0;
   public static final double EMBER_SPIT_RADIUS = 0.3;
   public static final int EMBER_SPIT_LAUNCH = 8;
   public static final float EMBER_SPIT_DAMAGE = 2.0F;
   public static final double BELLOWS_REACH = 6.0;
   public static final double BELLOWS_HALF_DEG = 30.0;
   public static final double BELLOWS_MOUTH_Y = 1.55;
   public static final double BELLOWS_MOUTH_OUT = 0.85;
   public static final int BELLOWS_TELL = 16;
   public static final int BELLOWS_FRONT = 8;
   public static final int BELLOWS_ROLL = 16;
   public static final float BELLOWS_DAMAGE = 8.0F;
   public static final double FURNACE_FIST_RADIUS = 2.0;
   public static final double FURNACE_FIST_OUT = 1.65;
   public static final double FURNACE_FIST_SIDE = 0.9;
   public static final int FURNACE_FIST_TELL = 16;
   public static final int FURNACE_FIST_SECOND = 12;
   public static final double SLAG_POOL_RADIUS = 1.5;
   public static final int SLAG_POOL_TELL = 14;
   public static final int SLAG_POOL_DURATION = 60;
   public static final int SLAG_POOL_EVERY = 20;
   public static final float SLAG_POOL_DAMAGE = 2.0F;
   public static final double[][] SLAG_POOL_OFFSETS = new double[][]{{0.0, 0.0}, {2.6, 1.6}, {-2.6, 1.6}};
   public static final double CLAPPER_STRIKE_REACH = 1.5;
   public static final int CLAPPER_STRIKE_TELL = 12;
   public static final int CLAPPER_STRIKE_HIT = 14;
   public static final float CLAPPER_STRIKE_DAMAGE = 6.0F;
   public static final double SONIC_CHIRP_REACH = 5.0;
   public static final double SONIC_CHIRP_HALF_DEG = 20.0;
   public static final int SONIC_CHIRP_TELL = 10;
   public static final int SONIC_CHIRP_SILENCE_TICKS = 20;
   public static final double GEAR_HAMMER_RADIUS = 2.0;
   public static final double GEAR_HAMMER_OUT = 2.55;
   public static final double GEAR_HAMMER_SIDE = 1.05;
   public static final int GEAR_HAMMER_TELL = 18;
   public static final int GEAR_HAMMER_HIT = 20;
   public static final float GEAR_HAMMER_DAMAGE = 10.0F;
   public static final double GREAT_TOLL_RADIUS = 7.0;
   public static final int GREAT_TOLL_TELL = 42;
   public static final int GREAT_TOLL_WAVE_LIFE = 20;
   public static final double GREAT_TOLL_BELL_Y = 2.88;
   public static final double GREAT_TOLL_BELL_X = 0.6;
   public static final double GREAT_TOLL_BELL_OUT = 0.52;
   public static final float GREAT_TOLL_DAMAGE = 10.0F;
   public static final int TOLL_CASCADE_COUNT = 3;
   public static final int TOLL_CASCADE_STAGGER = 30;
   public static final int[] TOLL_CASCADE_HITS = new int[]{43, 73, 103};

   private HideoutMoveRules() {
   }

   public static double bellowsFrontAt(double u) {
      double clamped = Math.max(0.0, Math.min(1.0, u / 8.0));
      return 0.85 + 5.15 * (1.0 - Math.pow(1.0 - clamped, 2.2));
   }

   public static double bellowsDropAt(double d) {
      double ratio = Math.min(1.0, Math.max(0.0, d) / 6.0);
      return 1.55 - 0.8 * Math.pow(ratio, 1.2);
   }

   public static double greatTollWaveRadius(double u) {
      if (u < 0.0) {
         return 0.0;
      } else {
         double p = Math.min(1.0, u / 13.0);
         return 0.8 + 6.2 * (1.0 - Math.pow(1.0 - p, 1.8));
      }
   }

   public static HideoutMoveRules.Point2 forwardSideSpot(double originX, double originZ, float yawDeg, double ahead, double right) {
      double rad = Math.toRadians(yawDeg);
      double fx = -Math.sin(rad);
      double fz = Math.cos(rad);
      double rx = -fz;
      return new HideoutMoveRules.Point2(originX + fx * ahead + rx * right, originZ + fz * ahead + fx * right);
   }

   public static HideoutMoveRules.Point2 furnaceFistSpot(double originX, double originZ, float yawDeg, int fistIndex) {
      double side = fistIndex == 0 ? 0.9 : -0.9;
      return forwardSideSpot(originX, originZ, yawDeg, 1.65, side);
   }

   public static HideoutMoveRules.Point2 gearHammerSpot(double originX, double originZ, float yawDeg) {
      return forwardSideSpot(originX, originZ, yawDeg, 2.55, 1.05);
   }

   public static boolean inCircle(double cx, double cz, double radius, double px, double pz) {
      double dx = px - cx;
      double dz = pz - cz;
      return dx * dx + dz * dz <= radius * radius + 1.0E-9;
   }

   public static boolean inRing(double cx, double cz, double inner, double outer, double px, double pz) {
      double dx = px - cx;
      double dz = pz - cz;
      double d2 = dx * dx + dz * dz;
      return d2 >= inner * inner - 1.0E-9 && d2 <= outer * outer + 1.0E-9;
   }

   public static boolean inCone(double ox, double oz, float yawDeg, double reach, double halfAngleDeg, double px, double pz) {
      double dx = px - ox;
      double dz = pz - oz;
      double dist2 = dx * dx + dz * dz;
      if (dist2 > reach * reach + 1.0E-9) {
         return false;
      } else if (dist2 < 1.0E-12) {
         return true;
      } else {
         double rad = Math.toRadians(yawDeg);
         double fx = -Math.sin(rad);
         double fz = Math.cos(rad);
         double dot = (dx * fx + dz * fz) / Math.sqrt(dist2);
         return dot >= Math.cos(Math.toRadians(halfAngleDeg)) - 1.0E-9;
      }
   }

   public static double walkDistanceDuring(int tellTicks) {
      return Math.max(0, tellTicks) * 0.21585000000000001;
   }

   public static boolean escapableAtWalkSpeed(double radius, int tellTicks) {
      return walkDistanceDuring(tellTicks) > radius;
   }

   public record Point2(double x, double z) {
   }
}
