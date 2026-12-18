package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;

public final class WitchSpellsMotion implements CloverMoveMotion {
   public static final WitchSpellsMotion MOTION = new WitchSpellsMotion();
   public static final double ASH_RADIUS = 1.75;
   public static final double THREAD_RADIUS = 2.5;
   public static final double RAKE_START = 1.0;
   public static final double RAKE_REACH = 9.0;
   public static final double RAKE_HALF = 1.15;
   public static final double CURSE_RADIUS = 2.2;
   private static final double TAU = Math.PI * 2;
   private static final double DECAL_Y = -0.011;
   private static final double TELL_Y = -0.007;
   private static final double CLOUD_G = 0.012;
   private static final double CLOUD_DRAG = 5.5;
   private static final double CLOD_G = 0.055;
   private static final double CLOD_REST = 0.12;
   private static final int STAKES = 6;
   private static final double[] TUGS = new double[]{10.0, 22.0};
   private static final double[] H_BAND = new double[]{0.58, 1.48, 0.95, 1.7, 0.76, 1.26};
   private static final double PIECE = 1.2;
   private static final int PIECES = 16;
   private static final double LAND = 2.0;
   private static final double GATHER = 4.0;
   private static final double RECOIL = 6.0;
   private static final int[] GUYS = new int[]{1, 2};
   private static final int[] CONTROLS = new int[]{4, 5};
   private static final double[][] CROWN = new double[][]{{5.0, 0.72}, {1.0, 0.28}};
   public static final double CREST_POW = 1.415;
   private static final double HEAD_BACK = 0.6;
   private static final double LIGHT_BACK = 0.9;
   private static final double HEAD_Y = 1.1;
   public static final double RAKE_SPAN = 8.0;
   private static final int SIPHON_WISPS = 10;
   private static final double SIPHON_FLOW = 15.0;

   private WitchSpellsMotion() {
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      String var5 = ctx.def().id();

      return switch (var5) {
         case "witch_ash_volley" -> ashPath(fn, t, ctx);
         case "witch_thread_snare" -> threadPath(fn, t, ctx);
         case "witch_cinder_rake" -> rakePath(fn, t, ctx);
         case "witch_curse_bloom" -> cursePath(fn, t, ctx);
         default -> throw new IllegalArgumentException("Unknown witch spell motion: " + ctx.def().id());
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      String var5 = ctx.def().id();

      return switch (var5) {
         case "witch_ash_volley" -> {
            if (!"lightScale".equals(fn)) {
               throw new IllegalArgumentException("witch_ash_volley exports no scale " + fn);
            }

            yield ashLightScale(t, ctx);
         }
         case "witch_cinder_rake" -> {
            if (!"wakeLightScale".equals(fn)) {
               throw new IllegalArgumentException("witch_cinder_rake exports no scale " + fn);
            }

            yield rakeLightScale(t, ctx);
         }
         case "witch_curse_bloom" -> {
            if ("hexLightScale".equals(fn)) {
               yield curseLightScale(t, ctx);
            } else {
               if (!"siphonScale".equals(fn)) {
                  throw new IllegalArgumentException("witch_curse_bloom exports no scale " + fn);
               }

               yield siphonScale(t, ctx);
            }
         }
         default -> throw new IllegalArgumentException("No scale function " + fn + " for " + ctx.def().id());
      };
   }

   private static double smooth(double x) {
      double u = Math.max(0.0, Math.min(1.0, x));
      return u * u * (3.0 - 2.0 * u);
   }

   private static double[] mix(double[] a, double[] b, double k) {
      return new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
   }

   private static double[] add(double[] a, double[] b, double k) {
      return new double[]{a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
   }

   private static double[] aimGround(CloverMoveMotion.Context ctx) {
      double[] f = ctx.anchor("target_feet", ctx.beat("release"));
      return new double[]{f[0], f[1], f[2]};
   }

   private static double[] ashPath(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "volley" -> ashVolley(t, ctx, (int)ctx.params().num("k", 0.0));
         case "lead" -> ashVolley(t, ctx, 0);
         case "shed" -> ashShed(t, ctx);
         case "clod" -> ashClod(t, ctx);
         case "mark" -> aimGround(ctx);
         case "ground" -> {
            double[] g = aimGround(ctx);
            yield new double[]{g[0], g[1] + -0.011, g[2]};
         }
         case "tell" -> {
            double[] g = aimGround(ctx);
            yield new double[]{g[0], g[1] + -0.007, g[2]};
         }
         case "lightPool" -> ashLightPool(t, ctx);
         case "palm" -> ashPalm(ctx, Math.min(ctx.start() + t, ctx.beat("travel")));
         case "heading" -> {
            double[] g = aimGround(ctx);
            double d = Math.hypot(g[0], g[2]);
            yield d > 1.0E-6 ? new double[]{g[0] / d, 0.0, g[2] / d} : new double[]{0.0, 0.0, -1.0};
         }
         case "impactChest" -> add(aimGround(ctx), new double[]{0.0, 0.9, 0.0}, 1.0);
         default -> throw new IllegalArgumentException("witch_ash_volley exports no " + fn);
      };
   }

   private static double[] ashPalm(CloverMoveMotion.Context ctx, double tick) {
      CloverMoveCore.Frame f = ctx.frame("hand", tick);
      return new double[]{f.at()[0] - f.up()[0] * 0.24, f.at()[1] + 0.14 - f.up()[1] * 0.24, f.at()[2] - f.up()[2] * 0.24};
   }

   private static double[] ashVolley(double t, CloverMoveMotion.Context ctx, int k) {
      double release = ctx.beat("release");
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double tick = ctx.start() + t;
      double delay = k == 0 ? 0.0 : (k == 1 ? 1.0 : 2.0);
      double[] a0 = ashPalm(ctx, travel);
      double[] g = aimGround(ctx);
      if (tick <= travel + delay) {
         double[] h = ashPalm(ctx, Math.min(tick, travel));
         double ang = k * 2.094 + 0.42 * (tick - release);
         double orbit = k == 0 ? 0.04 : 0.22 * smooth((tick - release) / 5.0);
         return new double[]{h[0] + StrictMath.cos(ang) * orbit, h[1] + (k == 0 ? 0.04 : 0.1 * StrictMath.sin(ang)), h[2] + StrictMath.sin(ang) * orbit};
      } else {
         double span = Math.max(1.0, impact - (travel + delay));
         double u = Math.min(1.0, (tick - (travel + delay)) / span);
         double e = u * (0.65 + 0.35 * u);
         double side = k == 0 ? 0.0 : (k == 1 ? -0.58 : 0.54);
         double arcY = (k == 0 ? 0.72 : (k == 1 ? 0.96 : 0.56)) * StrictMath.sin(Math.PI * u);
         double spreadX = k == 0 ? 0.0 : (k == 1 ? -0.32 : 0.34);
         double spreadZ = k == 0 ? 0.0 : (k == 1 ? 0.24 : -0.22);
         double dx = g[0] + spreadX - a0[0];
         double dz = g[2] + spreadZ - a0[2];
         double hl = CloverMoveCore.hypot(dx, dz);
         if (hl == 0.0) {
            hl = 1.0;
         }

         double rx = -dz / hl;
         double rz = dx / hl;
         double bend = side * StrictMath.sin(Math.PI * u);
         return new double[]{a0[0] + dx * e + rx * bend, a0[1] + (g[1] + 0.16 - a0[1]) * e + arcY, a0[2] + dz * e + rz * bend};
      }
   }

   private static double[] ashShed(double t, CloverMoveMotion.Context ctx) {
      int k = (int)ctx.params().num("k", 0.0);
      double[] a = ashVolley(0.0, ctx, k);
      double[] b = ashVolley(0.25, ctx, k);
      double vx = (b[0] - a[0]) * 4.0;
      double vy = (b[1] - a[1]) * 4.0;
      double vz = (b[2] - a[2]) * 4.0;
      double sp = CloverMoveCore.hypot(vx, vy, vz);
      if (sp == 0.0) {
         sp = 1.0;
      }

      double dx = vx / sp;
      double dy = vy / sp;
      double dz = vz / sp;
      double hl = CloverMoveCore.hypot(dx, dz);
      if (hl == 0.0) {
         hl = 1.0;
      }

      double side = ctx.params().num("side", 0.0);
      double up = ctx.params().num("up", 0.0);
      double tt = Math.max(0.0, t);
      double drag = 5.5 * (1.0 - StrictMath.exp(-tt / 5.5));
      double carry = Math.min(0.22 * sp, 0.45);
      double floor = aimGround(ctx)[1] + 0.16;
      return new double[]{
         a[0] + (dx * carry - dz / hl * side) * drag,
         Math.max(floor, a[1] + (dy * carry + up) * drag - 0.006 * tt * tt),
         a[2] + (dz * carry + dx / hl * side) * drag
      };
   }

   public static double clodLand(CloverMoveDef.Params p) {
      double vy = p.num("vy", 0.0);
      double y0 = p.num("y0", 0.0);
      return (vy + StrictMath.sqrt(vy * vy + 0.11 * (y0 - 0.12))) / 0.055;
   }

   public static double[] clodArc(double t, CloverMoveDef.Params p) {
      double a = p.num("a", 0.0);
      double v = p.num("v", 0.0);
      double vy = p.num("vy", 0.0);
      double y0 = p.num("y0", 0.0);
      double tt = Math.max(0.0, Math.min(t, clodLand(p)));
      return new double[]{StrictMath.cos(a) * v * tt, Math.max(0.12, y0 + vy * tt - 0.0275 * tt * tt), StrictMath.sin(a) * v * tt};
   }

   private static double[] ashClod(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double[] g = aimGround(ctx);
      double[] o = clodArc(tick - ctx.beat("impact"), ctx.params());
      return new double[]{g[0] + o[0], g[1] + o[1], g[2] + o[2]};
   }

   private static double[] ashLightPool(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double[] g = aimGround(ctx);
      if (tick < travel + 1.0) {
         return null;
      } else if (tick >= impact) {
         return new double[]{g[0], g[1] + 0.032, g[2]};
      } else {
         double[] p = ashVolley(tick - ctx.start(), ctx, 0);
         return new double[]{p[0], g[1] + 0.032, p[2]};
      }
   }

   private static double ashLightScale(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      if (tick < travel + 1.0) {
         return 0.0;
      } else if (tick <= impact) {
         double u = (tick - (travel + 1.0)) / Math.max(1.0, impact - (travel + 1.0));
         return 0.45 + 0.85 * smooth(u);
      } else {
         return Math.max(0.0, 1.35 * StrictMath.exp(-(tick - impact) / 4.2));
      }
   }

   private static double[] threadPath(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "palm" -> threadHand(ctx, Math.min(ctx.start() + t, ctx.beat("dissipate")));
         case "strandPoint" -> {
            double[][] piece = strandPiece(t, ctx);
            yield piece == null ? null : piece[0];
         }
         case "strandDir" -> {
            double[][] piece = strandPiece(t, ctx);
            yield piece == null ? null : piece[1];
         }
         case "stake" -> {
            double[] g = aimGround(ctx);
            double[] sp = stakePos((int)ctx.params().num("k", 0.0), 2.4);
            yield new double[]{g[0] + sp[0], g[1] + sp[1], g[2] + sp[2]};
         }
         case "cageCenter" -> {
            double[] g = aimGround(ctx);
            yield new double[]{g[0], g[1] + 1.0, g[2]};
         }
         case "mark" -> aimGround(ctx);
         case "tell" -> {
            double[] g = aimGround(ctx);
            yield new double[]{g[0], g[1] + -0.007, g[2]};
         }
         case "ground" -> {
            double[] g = aimGround(ctx);
            yield new double[]{g[0], g[1] + -0.011, g[2]};
         }
         case "knot" -> {
            double[] g = aimGround(ctx);
            double tick = ctx.start() + t;
            double impact = ctx.beat("impact");
            double dissipate = ctx.beat("dissipate");
            double[] p = cagePoint((int)ctx.params().num("k", 0.0), 0.5, Math.max(0.0, tick - impact), dissipate - impact);
            yield new double[]{g[0] + p[0], g[1] + p[1], g[2] + p[2]};
         }
         default -> throw new IllegalArgumentException("witch_thread_snare exports no " + fn);
      };
   }

   private static double[] threadHand(CloverMoveMotion.Context ctx, double tick) {
      CloverMoveCore.Frame f = ctx.frame("hand", tick);
      return new double[]{f.at()[0] - f.up()[0] * 0.22, f.at()[1] + 0.08 - f.up()[1] * 0.22, f.at()[2] - f.up()[2] * 0.22};
   }

   private static double[] stakePos(int k, double radius) {
      double a = k * (Math.PI * 2) / 6.0 + 0.26;
      return new double[]{StrictMath.cos(a) * radius, 0.04, StrictMath.sin(a) * radius};
   }

   private static boolean has(int[] set, int k) {
      for (int v : set) {
         if (v == k) {
            return true;
         }
      }

      return false;
   }

   private static double[] crownPoint(int grp, double g, double rel) {
      return cagePoint((int)CROWN[grp][0], CROWN[grp][1], g, rel);
   }

   private static double[][] strandLine(int k, double tick, CloverMoveMotion.Context ctx) {
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double rel = ctx.beat("dissipate") - impact;
      double g = tick - impact;
      int grp = k % 2;
      boolean guy = has(GUYS, k);
      if (!(tick < travel) && !(g >= rel + 6.0) && (!(g >= 4.0) || guy || has(CONTROLS, k))) {
         CloverMoveCore.Frame f = ctx.frame("hand", tick);
         double side = grp != 0 ? -0.05 : 0.05;
         double[] a = new double[]{
            f.at()[0] - f.up()[0] * 0.22 + f.right()[0] * side,
            f.at()[1] + 0.08 - f.up()[1] * 0.22 + f.right()[1] * side,
            f.at()[2] - f.up()[2] * 0.22 + f.right()[2] * side
         };
         double[] gr = aimGround(ctx);
         double[] sp = stakePos(k, 2.4);
         double[] stakeAt = new double[]{gr[0] + sp[0], gr[1] + sp[1], gr[2] + sp[2]};
         if (g < 0.0) {
            double t0 = travel + k * 0.7;
            double t1 = impact - 2.0 - (5 - k) * 0.5;
            double p = (tick - t0) / (t1 - t0);
            if (p <= 0.0) {
               return null;
            } else if (p >= 1.0) {
               double dt = tick - t1;
               return new double[][]{a, stakeAt, {0.0, 0.07 * StrictMath.exp(-dt * 0.7) * StrictMath.sin(dt * 3.4), 0.0}};
            } else {
               double e = p * (0.55 + 0.45 * p);
               double arc = StrictMath.sin(Math.PI * e);
               double out = 0.75 * arc / 2.4;
               double[] b = mix(a, stakeAt, e);
               double slack = (1.0 - e) * (1.0 - e);
               return new double[][]{a, {b[0] + sp[0] * out, b[1] + 0.9 * arc, b[2] + sp[2] * out}, {sp[0] * 0.12 * slack, 0.38 * slack, sp[2] * 0.12 * slack}};
            }
         } else if (g <= rel) {
            double pluck = 0.0;

            for (double tg : TUGS) {
               double dt = g - tg;
               if (dt >= 0.0 && dt < 7.0) {
                  pluck += StrictMath.exp(-dt * 0.45) * StrictMath.sin(dt * 3.8 + k * 1.3) * (guy ? 0.06 : 0.1);
               }
            }

            return new double[][]{a, strandFar(guy, stakeAt, gr, grp, g, rel), {0.0, pluck, 0.0}};
         } else {
            double q = (g - rel) / 6.0;
            return new double[][]{a, mix(strandFar(guy, stakeAt, gr, grp, rel, rel), a, smooth(q)), {0.0, -0.25 * StrictMath.sin(Math.PI * q), 0.0}};
         }
      } else {
         return null;
      }
   }

   private static double[] strandFar(boolean guy, double[] stakeAt, double[] gr, int grp, double gg, double rel) {
      if (guy) {
         return stakeAt;
      } else {
         double[] c = crownPoint(grp, gg, rel);
         return mix(stakeAt, new double[]{gr[0] + c[0], gr[1] + c[1], gr[2] + c[2]}, smooth(gg / 4.0));
      }
   }

   private static double[][] strandPiece(double t, CloverMoveMotion.Context ctx) {
      double[][] line = strandLine((int)ctx.params().num("s", 0.0), ctx.start() + t, ctx);
      if (line == null) {
         return null;
      } else {
         double[] a = line[0];
         double[] b = line[1];
         double[] w = line[2];
         int j = (int)ctx.params().num("k", 0.0);
         double len = CloverMoveCore.hypot(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
         if (!(len < 1.2) && !(j * 1.2 >= len)) {
            double s = len > 19.2 ? 0.6 + j * (len - 1.2) / 15.0 : Math.min((j + 0.5) * 1.2, len - 0.6);
            double[] p0 = strandAt(a, b, w, (s - 0.6) / len);
            double[] p1 = strandAt(a, b, w, (s + 0.6) / len);
            return new double[][]{mix(p0, p1, 0.5), {p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2]}};
         } else {
            return null;
         }
      }
   }

   private static double[] strandAt(double[] a, double[] b, double[] w, double u) {
      double[] m = mix(a, b, u);
      double bow = StrictMath.sin(Math.PI * u);
      return new double[]{m[0] + w[0] * bow, m[1] + w[1] * bow, m[2] + w[2] * bow};
   }

   private static double[] cagePoint(int strand, double s, double g, double rel) {
      double a0 = strand * (Math.PI * 2) / 6.0 + 0.26;
      double a1 = (strand + 2) % 6 * (Math.PI * 2) / 6.0 + 0.26;
      double cinch = smooth(g / 5.0);
      double snap = g > rel ? smooth((g - rel) / 10.0) : 0.0;
      double vib = 0.0;

      for (double tg : TUGS) {
         double dt = g - tg;
         if (dt >= 0.0 && dt < 7.0) {
            vib += StrictMath.exp(-dt * 0.45) * StrictMath.sin(dt * 3.8 + strand * 1.1) * 0.08;
         }
      }

      double rOut = 2.4;
      double rIn = 0.44 + 0.42 * (1.0 - cinch) + 0.025 * StrictMath.sin(0.55 * g + strand) * cinch;
      double hBand = H_BAND[Math.floorMod(strand, 6)];
      double hMid = hBand * (1.0 - 0.85 * snap);
      if (s <= 0.28) {
         double u = s / 0.28;
         double x0 = StrictMath.cos(a0) * rOut;
         double z0 = StrictMath.sin(a0) * rOut;
         double x1 = StrictMath.cos(a0 + 0.34) * rIn;
         double z1 = StrictMath.sin(a0 + 0.34) * rIn;
         double sag = snap * 0.45 * StrictMath.sin(Math.PI * u);
         return new double[]{x0 + (x1 - x0) * u, 0.06 + (hMid - 0.06) * u + vib * StrictMath.sin(Math.PI * u) - sag, z0 + (z1 - z0) * u};
      } else if (s >= 0.72) {
         double u = (s - 0.72) / 0.28;
         double x0 = StrictMath.cos(a1 - 0.34) * rIn;
         double z0 = StrictMath.sin(a1 - 0.34) * rIn;
         double x1 = StrictMath.cos(a1) * rOut;
         double z1 = StrictMath.sin(a1) * rOut;
         double sag = snap * 0.45 * StrictMath.sin(Math.PI * u);
         return new double[]{x0 + (x1 - x0) * u, hMid + (0.06 - hMid) * u + vib * StrictMath.sin(Math.PI * u) - sag, z0 + (z1 - z0) * u};
      } else {
         double u = (s - 0.28) / 0.44;
         double dA = a1 - 0.34 - (a0 + 0.34);

         while (dA < 0.0) {
            dA += Math.PI * 2;
         }

         double sweep = strand % 2 == 0 ? dA + (Math.PI * 7.0 / 10.0) : dA;
         double a = a0 + 0.34 + sweep * u;
         double yCoil = hMid + (strand % 2 != 0 ? 0.34 : -0.28) * (u - 0.5) * (1.0 - 0.85 * snap);
         return new double[]{StrictMath.cos(a) * rIn, Math.max(0.05, yCoil + vib * 0.5), StrictMath.sin(a) * rIn};
      }
   }

   private static WitchSpellsMotion.Lane rakeLane(CloverMoveMotion.Context ctx) {
      double[] g = ctx.anchor("target_feet", ctx.beat("release"));
      double d = CloverMoveCore.hypot(g[0], g[2]);
      double[] f = d > 1.0E-6 ? new double[]{g[0] / d, 0.0, g[2] / d} : new double[]{0.0, 0.0, -1.0};
      return new WitchSpellsMotion.Lane(f, g[1]);
   }

   private static double[] rakePath(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "heading" -> rakeLane(ctx).f();
         case "apex" -> new double[]{0.0, rakeLane(ctx).y() + -0.007, 0.0};
         case "wakeGround" -> {
            WitchSpellsMotion.Lane l = rakeLane(ctx);
            yield add(new double[]{0.0, l.y() + -0.011, 0.0}, l.f(), 5.0);
         }
         case "palm" -> {
            CloverMoveCore.Frame f = ctx.frame("hand", Math.min(ctx.start() + t, ctx.beat("travel") + 1.0));
            yield new double[]{f.at()[0] - f.up()[0] * 0.25, f.at()[1] + 0.08 - f.up()[1] * 0.25, f.at()[2] - f.up()[2] * 0.25};
         }
         case "crest" -> {
            double tick = ctx.start() + t;
            WitchSpellsMotion.Lane l = rakeLane(ctx);
            yield !(tick < ctx.beat("travel")) && !(tick > ctx.beat("impact") + 3.0)
               ? add(new double[]{0.0, l.y() + 1.1, 0.0}, l.f(), Math.max(1.0, rakeFront(tick, ctx) - 0.6))
               : null;
         }
         case "wakeLight" -> {
            double tick = ctx.start() + t;
            WitchSpellsMotion.Lane l = rakeLane(ctx);
            yield !(tick < ctx.beat("travel")) && !(tick > ctx.beat("impact") + 8.0)
               ? add(new double[]{0.0, l.y() + 0.032, 0.0}, l.f(), Math.max(1.0, rakeFront(tick, ctx) - 0.9))
               : null;
         }
         case "wakeSeep" -> {
            double tick = ctx.start() + t;
            WitchSpellsMotion.Lane l = rakeLane(ctx);
            if (tick < ctx.beat("travel") + 2.0) {
               yield null;
            } else {
               double k = Math.floor(tick * 2.0);
               double u = k * 0.6180339887 - Math.floor(k * 0.6180339887);
               double v = k * 0.7548776662 - Math.floor(k * 0.7548776662);
               double back = Math.max(1.4, rakeFront(tick, ctx) - 1.6);
               double[] r = new double[]{-l.f()[2], 0.0, l.f()[0]};
               yield add(add(new double[]{0.0, l.y() + 0.12, 0.0}, l.f(), 1.3 + (back - 1.0 - 0.3) * u), r, (v - 0.5) * 1.5 * 1.15);
            }
         }
         case "corridorBase" -> new double[]{0.0, rakeLane(ctx).y(), 0.0};
         default -> throw new IllegalArgumentException("witch_cinder_rake exports no " + fn);
      };
   }

   public static double crestDist(double k, double span) {
      double u = Math.max(0.0, Math.min(1.0, k / Math.max(1.0, span)));
      return 1.0 + 8.0 * (1.0 - StrictMath.pow(1.0 - u, 1.415));
   }

   public static boolean rakeCrestReached(double along, double k) {
      return along <= crestDist(k, 8.0);
   }

   private static double rakeFront(double tick, CloverMoveMotion.Context ctx) {
      return crestDist(tick - ctx.beat("travel"), ctx.beat("impact") - ctx.beat("travel"));
   }

   private static double rakeLightScale(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      if (tick < travel) {
         return 0.0;
      } else {
         return tick <= impact ? 0.55 + 0.45 * smooth((tick - travel) / 2.0) : Math.max(0.0, StrictMath.exp(-(tick - impact) / 2.6));
      }
   }

   private static double[] curseHandsMid(CloverMoveMotion.Context ctx, double tick) {
      double[] r = ctx.frame("hand", tick).at();
      double[] l = ctx.frame("offhand", tick).at();
      return new double[]{(r[0] + l[0]) * 0.5, (r[1] + l[1]) * 0.5 + 0.08, (r[2] + l[2]) * 0.5};
   }

   private static double[] cursePath(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "palms" -> curseHandsMid(ctx, Math.min(ctx.start() + t, ctx.beat("dissipate")));
         case "mark" -> aimGround(ctx);
         case "tell" -> {
            double[] g = aimGround(ctx);
            yield new double[]{g[0], g[1] + -0.007, g[2]};
         }
         case "ground" -> {
            double[] g = aimGround(ctx);
            yield new double[]{g[0], g[1] + -0.011, g[2]};
         }
         case "bloomCenter" -> {
            double[] g = aimGround(ctx);
            yield new double[]{g[0], g[1] + 1.15, g[2]};
         }
         case "siphon" -> curseSiphon(t, ctx);
         case "hexLight" -> {
            double tick = ctx.start() + t;
            double travel = ctx.beat("travel");
            double dissipate = ctx.beat("dissipate");
            double[] g = aimGround(ctx);
            yield !(tick < travel) && !(tick > dissipate + 4.0) ? new double[]{g[0], g[1] + 0.032, g[2]} : null;
         }
         default -> throw new IllegalArgumentException("witch_curse_bloom exports no " + fn);
      };
   }

   private static double siphonU(double tick, CloverMoveMotion.Context ctx) {
      double age = tick - (ctx.beat("impact") + 2.0);
      double dissipate = ctx.beat("dissipate");
      if (!(age < 0.0) && !(tick > dissipate + 8.0)) {
         double u = (ctx.params().num("k", 0.0) / 10.0 + age / 15.0) % 1.0;
         return !(u > age / 8.0) && !(u < (tick - dissipate) / 8.0) ? u : -1.0;
      } else {
         return -1.0;
      }
   }

   private static double[] curseSiphon(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double u = siphonU(tick, ctx);
      if (u < 0.0) {
         return null;
      } else {
         double[] g = aimGround(ctx);
         double[] dst = curseHandsMid(ctx, Math.min(tick, ctx.beat("dissipate")));
         double dx = dst[0] - g[0];
         double dz = dst[2] - g[2];
         double hl = CloverMoveCore.hypot(dx, dz);
         if (hl == 0.0) {
            hl = 1.0;
         }

         double[] src = new double[]{g[0] + 0.45 * dx / hl, g[1] + 0.85, g[2] + 0.45 * dz / hl};
         double[] p = mix(src, dst, u);
         double arc = StrictMath.sin(Math.PI * u);
         double wave = 0.5 * arc + 0.16 * arc * StrictMath.sin((Math.PI * 3) * u - 0.3 * tick);
         return new double[]{p[0] - dz / hl * wave, p[1] + 0.22 * arc + 0.08 * arc * StrictMath.cos((Math.PI * 3) * u - 0.3 * tick), p[2] + dx / hl * wave};
      }
   }

   private static double siphonScale(double t, CloverMoveMotion.Context ctx) {
      double u = siphonU(ctx.start() + t, ctx);
      return u < 0.0 ? 0.0 : (1.15 - 0.55 * u) * smooth(u / 0.08 + 0.35) * smooth((1.0 - u) / 0.07 + 0.3);
   }

   private static double curseLightScale(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double dissipate = ctx.beat("dissipate");
      if (tick < travel) {
         return 0.0;
      } else if (tick < impact) {
         return 0.35 + 0.75 * smooth((tick - travel) / Math.max(1.0, impact - travel));
      } else {
         return tick <= dissipate - 8.0
            ? 1.15 + 0.12 * StrictMath.sin((tick - impact) * 0.45)
            : Math.max(0.0, 1.15 * (1.0 - smooth((tick - (dissipate - 8.0)) / 12.0)));
      }
   }

   private record Lane(double[] f, double y) {
   }
}
