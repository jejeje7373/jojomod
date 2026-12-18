package com.blockclover.client.combat;

public final class BoarDustMotion {
   public static final int TRAIL = 0;
   public static final int SCRAPE = 1;
   public static final int SKID = 2;
   public static final int CRASH = 3;
   private static final int[] LIFE = new int[]{30, 14, 26, 26};
   public static final String CLIP = "charge";
   private static final int[] SCRAPE_AT = new int[]{10, 20};
   public static final double RUSH_FROM = 5.0;
   public static final double KEEP = 0.5;
   public static final double LUNGE_FROM = 12.0;
   static final int LUNGE_TICKS = 2;
   static final int ARMED = 10;
   static final int SLOW = 2;

   private BoarDustMotion() {
   }

   public static void pieces(BoarDustMotion.Kick k, double age, boolean detail, BoarDustMotion.Sink out) {
      double s = k.scale();
      double sx = -k.dz();
      double sz = k.dx();
      switch (k.kind()) {
         case 0:
            double side = (k.n() & 1) == 0 ? 1.0 : -1.0;
            if ((k.n() & 1) == 0 || k.n() < 3) {
               double ux = age / k.life();
               double grow = 1.0 - cube(1.0 - Math.min(1.0, ux / 0.35));
               double radiusx = s * (0.2 + 0.4 * grow + 0.3 * ux) * (0.72 + 0.56 * rnd(k.seed(), 1));
               double backx = 0.8 * s * (1.0 - Math.exp(-age / 6.0));
               double wide = s * side * (0.22 + 0.3 * ux + 0.2 * rnd(k.seed(), 2));
               double lift = radiusx * 0.62 + s * (0.5 + 0.9 * rnd(k.seed(), 4)) * ux * ux;
               out.puff(
                  k.x() - k.dx() * backx + sx * wide,
                  k.y() + lift,
                  k.z() - k.dz() * backx + sz * wide,
                  radiusx,
                  ux,
                  6.28 * rnd(k.seed(), 3) + 3.2 * (1.0 - Math.exp(-age / 10.0)),
                  k.seed()
               );
            }

            if (!detail) {
               return;
            }

            if (k.n() % 3 == 0) {
               for (int i = 0; i < 2; i++) {
                  clod(
                     k,
                     k.y(),
                     k.dx(),
                     k.dz(),
                     k.seed(),
                     age,
                     10 + i * 4,
                     -(2.2 + 2.6 * rnd(k.seed(), 10 + i * 4)),
                     3.6 + 2.6 * rnd(k.seed(), 11 + i * 4),
                     (rnd(k.seed(), 12 + i * 4) - 0.5) * 3.2,
                     out
                  );
               }
            }

            if ((k.n() & 1) == 1 && age < 4.0) {
               double f = age / 4.0;
               double half = s * (0.28 + 0.24 * rnd(k.seed(), 20));
               double behind = s * (0.3 + 0.9 * rnd(k.seed(), 21));
               double wide = s * side * (0.75 + 0.35 * rnd(k.seed(), 22));
               out.streak(
                  k.x() - k.dx() * behind + sx * wide,
                  k.y() + s * (0.06 + 0.3 * rnd(k.seed(), 23)),
                  k.z() - k.dz() * behind + sz * wide,
                  half,
                  s * 1.5 / 16.0,
                  f
               );
            }
            break;
         case 1:
            double u = age / k.life();
            double radius = s * (0.12 + 0.2 * (1.0 - cube(1.0 - u)));
            double back = s * (0.25 + 0.7 * (1.0 - Math.exp(-age / 4.0)));
            out.puff(k.x() - k.dx() * back, k.y() + radius * 0.6 + s * 0.25 * u, k.z() - k.dz() * back, radius, u, 6.28 * rnd(k.seed(), 3) + 2.4 * u, k.seed());
            if (detail) {
               clod(
                  k,
                  k.y(),
                  k.dx(),
                  k.dz(),
                  k.seed(),
                  age,
                  10,
                  -(2.5 + 2.0 * rnd(k.seed(), 10)),
                  2.6 + 1.6 * rnd(k.seed(), 11),
                  (rnd(k.seed(), 12) - 0.5) * 2.0,
                  out
               );
            }
            break;
         case 2:
            double ux = age / k.life();

            for (int ix = 0; ix < 5; ix++) {
               int seed = k.seed() + ix * 977;
               double turn = (ix - 2) * 0.42 + (rnd(seed, 1) - 0.5) * 0.2;
               double cos = Math.cos(turn);
               double sin = Math.sin(turn);
               double fx = k.dx() * cos - k.dz() * sin;
               double fz = k.dz() * cos + k.dx() * sin;
               double reach = s * (0.5 + (1.5 + 0.9 * rnd(seed, 2)) * (1.0 - Math.exp(-age / 5.0)));
               double radiusx = s * (0.2 + 0.36 * (1.0 - cube(1.0 - Math.min(1.0, ux / 0.3))) + 0.1 * ux) * (0.85 + 0.3 * rnd(seed, 4));
               out.puff(
                  k.x() + fx * reach,
                  k.y() + radiusx * 0.6 + s * 0.55 * ux * ux,
                  k.z() + fz * reach,
                  radiusx,
                  Math.min(1.0, ux * (1.0 + 0.25 * rnd(seed, 5))),
                  6.28 * rnd(seed, 3) - 2.6 * (1.0 - Math.exp(-age / 8.0)),
                  seed
               );
               if (detail && (ix & 1) == 0) {
                  clod(k, k.y(), fx, fz, seed, age, 10, 3.0 + 3.0 * rnd(seed, 10), 3.0 + 2.5 * rnd(seed, 11), 0.0, out);
               }
            }
            break;
         default:
            double ux = age / k.life();

            for (int i = 0; i < 7; i++) {
               int seed = k.seed() + i * 977;
               double turn = Math.PI * (i / 6.0) + (rnd(seed, 1) - 0.5) * 0.25;
               double out1 = s * (0.6 + (1.2 + 0.7 * rnd(seed, 2)) * (1.0 - Math.exp(-age / 4.5)));
               double backx = s * (0.1 + 0.2 * rnd(seed, 6) * (1.0 - Math.exp(-age / 7.0)));
               double radiusx = s * (0.2 + 0.32 * (1.0 - cube(1.0 - Math.min(1.0, ux / 0.25))) + 0.1 * ux) * (0.85 + 0.3 * rnd(seed, 4));
               double across = Math.cos(turn) * out1;
               double up = Math.sin(turn) * out1;
               out.puff(
                  k.x() - k.dx() * backx + sx * across,
                  Math.max(k.y() + up + s * 0.3 * ux, k.y() - s * 0.75 + radiusx * 0.6),
                  k.z() - k.dz() * backx + sz * across,
                  radiusx,
                  Math.min(1.0, ux * (1.3 + 0.2 * rnd(seed, 5))),
                  6.28 * rnd(seed, 3) + 2.8 * (1.0 - Math.exp(-age / 8.0)),
                  seed
               );
               if (detail && i < 6) {
                  clod(
                     k,
                     k.y() - s * 0.4,
                     k.dx(),
                     k.dz(),
                     seed,
                     age,
                     10,
                     -(1.5 + 4.0 * rnd(seed, 10)),
                     3.5 + 4.0 * rnd(seed, 11),
                     (rnd(seed, 12) - 0.5) * 9.0,
                     out
                  );
               }
            }
      }
   }

   private static void clod(
      BoarDustMotion.Kick k, double y0, double dx, double dz, int seed, double age, int salt, double along, double up, double across, BoarDustMotion.Sink out
   ) {
      double t = age / 20.0;
      double s = k.scale();
      double y = up * s * t - 11.0 * t * t;
      if (!(y < 0.0)) {
         double a = along * s * t;
         double c = across * s * t;
         out.clod(k.x() + dx * a - dz * c, y0 + y + 0.06, k.z() + dz * a + dx * c, s * (1.6 + 1.4 * rnd(seed, salt + 3)) / 16.0, seed + salt);
      }
   }

   private static double cube(double v) {
      return v * v * v;
   }

   public static int seed(int entityId, long tick) {
      return hash(entityId * 668265261 ^ (int)tick * 374761393);
   }

   static double rnd(int seed, int salt) {
      return (hash(seed + salt * -1640531535) >>> 8) / 1.6777216E7;
   }

   private static int hash(int h) {
      h = (h ^ h >>> 15) * -2048144789;
      h = (h ^ h >>> 13) * -1028477387;
      return h ^ h >>> 16;
   }

   public record Kick(
      int kind, long tick, double x, double y, double z, double dx, double dz, double scale, int seed, int n, float r, float g, float b, float light
   ) {
      public int life() {
         return BoarDustMotion.LIFE[this.kind];
      }
   }

   public interface Sink {
      void puff(double var1, double var3, double var5, double var7, double var9, double var11, int var13);

      void clod(double var1, double var3, double var5, double var7, int var9);

      void streak(double var1, double var3, double var5, double var7, double var9, double var11);
   }

   public static final class Tracker {
      private int armed;
      private int lastClipTick = -1;
      private int count;
      private int slow;
      private int fast;
      private boolean rushing;
      private double peak;

      public boolean rushing() {
         return this.rushing;
      }

      public int count() {
         return this.count;
      }

      public int step(int clipTick, double speed, boolean forward) {
         int out = -1;
         if (clipTick >= 0) {
            for (int at : BoarDustMotion.SCRAPE_AT) {
               if (this.lastClipTick < at && clipTick >= at && clipTick < at + 3) {
                  out = 1;
               }
            }

            this.armed = 10;
            this.fast = 0;
         } else {
            boolean open = this.armed > 0;
            this.armed = Math.max(0, this.armed - 1);
            this.fast = forward && speed >= 12.0 ? this.fast + 1 : 0;
            if (!this.rushing && forward && (open && speed >= 5.0 || this.fast >= 2)) {
               this.rushing = true;
               this.peak = speed;
               this.count = 0;
               this.armed = 0;
               this.slow = 0;
            }
         }

         this.lastClipTick = clipTick;
         if (this.rushing && clipTick < 0) {
            this.peak = Math.max(this.peak, speed);
            if (speed >= this.peak * 0.5 && forward) {
               this.slow = 0;
               out = 0;
               this.count++;
            } else if (++this.slow >= 2) {
               this.rushing = false;
               out = 2;
               this.count++;
            }
         } else if (this.rushing) {
            this.rushing = false;
         }

         return out;
      }
   }
}
