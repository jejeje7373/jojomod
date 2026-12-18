package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverSkillKitLink;
import com.blockclover.magic.RevchiRelayPositions;
import com.blockclover.skill.SkillCueState;
import com.google.gson.JsonElement;
import org.jspecify.annotations.Nullable;

public final class RevchiIronChainMotion implements CloverMoveMotion {
   public static final double TIP_RADIUS = 0.22;
   public static final double BODY_RADIUS = 0.18;
   private static final double RAD = Math.PI / 180.0;
   private static final double PITCH = 0.3125;
   private static final double TIPL = 0.4375;
   private static final int UNIT = 4;
   private static final int LINKS = 28;
   private static final double LEN = 9.625;
   private static final double STAG = 1.5;
   private static final double SPEED = 1.3;
   private static final double BEAT = 1.0;
   private static final double SWING = 4.0;
   private static final double BURY = 0.26;
   private static final double EMERGED = 1.6875;
   private static final double AX = 0.58;
   private static final double BZ = 0.32;
   private static final double LOOSE = 1.3;
   private static final int ARC_N = 32;
   private static final double AWAY = 2.0;
   private static final double RISE = 0.7;
   private static final double SPINE_TOP = 0.24;
   private static final double SPINE_BACK = 0.05;
   private static final double[] TUGS = new double[]{24.0, 30.0};
   private static final RevchiIronChainMotion.Chain[] CHAINS = new RevchiIronChainMotion.Chain[]{
      new RevchiIronChainMotion.Chain(1.0, 1.02, 1.2, 0.0, 232.0, 2.35, 52.0, 1.1, 2.6),
      new RevchiIronChainMotion.Chain(-1.0, 1.44, 1.27, 0.05, 128.0, 2.6, 292.0, -1.1, 2.9),
      new RevchiIronChainMotion.Chain(1.0, 0.8, 0.97, 0.1, 338.0, 2.15, 150.0, 0.1, 3.6)
   };
   private static final RevchiIronChainMotion.Geom[] GEOM = new RevchiIronChainMotion.Geom[]{geom(CHAINS[0]), geom(CHAINS[1]), geom(CHAINS[2])};

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "lash" -> lash(t, ctx);
         case "spine" -> spineTop(ctx);
         case "stake" -> stake(t, ctx);
         case "landing" -> landing(t, ctx);
         case "relayWarningGround" -> relayWarningGround(t, cueRow(ctx));
         case "relayDeparture" -> relayDeparture(t, cueRow(ctx));
         case "relayWarningHead" -> relayWarningHead(t, cueRow(ctx));
         case "relayWarningHeadDirection" -> relayWarningHeadDirection(t, cueRow(ctx));
         case "relayWarningRear" -> relayWarningRear(t, cueRow(ctx), cueCasterPos(ctx));
         case "relayWarningRearDirection" -> relayWarningRearDirection(t, cueRow(ctx), cueCasterPos(ctx));
         case "relayMissGround" -> relayMissGround(cueRow(ctx));
         case "relayMissRingEarly" -> relayMissRingEarly(cueRow(ctx));
         case "relayMissRear" -> relayMissRear(cueRow(ctx), cueCasterPos(ctx));
         case "relayMissRearDirection" -> relayMissRearDirection(cueRow(ctx), cueCasterPos(ctx));
         case "relayDash" -> relayDash(t, cueRow(ctx), paramInt(ctx, "k", 0));
         case "relayDashDirection" -> relayDashDirection(t, cueRow(ctx), paramInt(ctx, "k", 0));
         case "relayMissHead" -> relayMissHead(t, cueRow(ctx));
         case "relayMissDash" -> relayMissDash(t, cueRow(ctx), paramInt(ctx, "k", 0));
         case "relayMissHeadDirection" -> relayMissHeadDirection(cueRow(ctx));
         case "relayMissDashDirection" -> relayMissDashDirection(cueRow(ctx), paramInt(ctx, "k", 0));
         case "relayLink" -> relayLink(cueRow(ctx), cueRecipientWrist(t, ctx, false), paramInt(ctx, "k", 0), paramInt(ctx, "parity", 0));
         case "relayLinkDirection" -> relayLinkDirection(cueRow(ctx), cueRecipientWrist(t, ctx, false), paramInt(ctx, "k", 0), paramInt(ctx, "parity", 0));
         case "relayBodyBase" -> relayBodyBase(t, cueRow(ctx), ctx.anchor("target_feet", ctx.start() + t));
         case "exchangeIron" -> {
            boolean released = paramBool(ctx, "released");
            yield exchangeIron(
               t,
               cueRow(ctx),
               paramInt(ctx, "k", 0),
               ctx.params().num("baseHold", 16.0),
               released,
               cueRecipientWrist(t, ctx, released),
               cuePrimaryPos(ctx),
               ctx.anchor("target_feet", ctx.start() + t)
            );
         }
         case "exchangeDirection" -> {
            boolean released = paramBool(ctx, "released");
            yield exchangeDirection(
               t,
               cueRow(ctx),
               paramInt(ctx, "k", 0),
               ctx.params().num("baseHold", 16.0),
               released,
               cueRecipientWrist(t, ctx, released),
               cuePrimaryPos(ctx),
               ctx.anchor("target_feet", ctx.start() + t)
            );
         }
         case "exchangeLock" -> {
            boolean released = paramBool(ctx, "released");
            yield exchangeLock(
               t, cueRow(ctx), ctx.params().num("baseHold", 16.0), released, cueRecipientWrist(t, ctx, released), ctx.anchor("target_feet", ctx.start() + t)
            );
         }
         case "relayReleaseSite" -> cueRecipientWrist(0.0, ctx, true);
         case "relaySplit" -> relaySplit(t, cueRow(ctx), cueRecipientWrist(0.0, ctx, true));
         case "relayLooseLink" -> relayLooseLink(t, cueRow(ctx), cueRecipientWrist(0.0, ctx, true), paramInt(ctx, "k", 0), paramInt(ctx, "parity", 0));
         case "relayLooseDirection" -> relayLooseDirection(t, cueRow(ctx), cueRecipientWrist(0.0, ctx, true), paramInt(ctx, "k", 0), paramInt(ctx, "parity", 0));
         default -> throw new IllegalArgumentException("revchi_iron_chain_binding.motion.js exports no " + fn);
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "relayMissRearScale" -> relayMissRearScale(cueRow(ctx));
         case "exchangeLockScale" -> exchangeLockScale(t, cueRow(ctx), ctx.params().num("baseHold", 16.0), paramBool(ctx, "released"));
         default -> throw new IllegalArgumentException("revchi_iron_chain_binding.motion.js exports no scale " + fn);
      };
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "relayMissDissolve" -> new CloverMoveMotion.Look(null, relayMissDissolve(t));
         case "relaySpentRing" -> new CloverMoveMotion.Look(null, relaySpentRing(t));
         case "relayLooseFinish" -> new CloverMoveMotion.Look(null, relayLooseFinish(t, paramInt(ctx, "k", 0), paramInt(ctx, "parity", 0)));
         default -> throw new IllegalArgumentException("revchi_iron_chain_binding.motion.js exports no look " + fn);
      };
   }

   private static int paramInt(CloverMoveMotion.Context ctx, String key, int fallback) {
      return (int)Math.round(ctx.params().num(key, fallback));
   }

   private static boolean paramBool(CloverMoveMotion.Context ctx, String key) {
      JsonElement el = ctx.params().json().get(key);
      if (el != null && el.isJsonPrimitive()) {
         return el.getAsJsonPrimitive().isNumber() ? el.getAsDouble() != 0.0 : el.getAsBoolean();
      } else {
         return false;
      }
   }

   @Nullable
   private static RevchiIronChainMotion.RelayRow cueRow(CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      if (cue == null) {
         return null;
      } else {
         RevchiRelayPositions coords = RevchiRelayPositions.of(cue);
         double[] origin = coords.origin();
         double[] pos = coords.ring();
         if (origin != null && pos != null) {
            double radius = cue.number("radius", 1.75);
            double start = cue.number("start", cue.from());
            double impactAt = cue.number("impactAt", start + 14.0);
            double from = cue.number("from", cue.from());
            double tick = cue.number("tick", from);
            double[] endPos = coords.end();
            double endGroundY = cue.number("endGroundY", endPos != null ? endPos[1] : pos[1]);
            return new RevchiIronChainMotion.RelayRow(origin, pos, radius, start, impactAt, from, endPos, endGroundY, tick);
         } else {
            return null;
         }
      }
   }

   private static double[] cueCasterPos(CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      return cue != null && RevchiRelayPositions.of(cue).caster() != null ? RevchiRelayPositions.of(cue).caster() : ctx.anchor("feet", ctx.start());
   }

   @Nullable
   private static double[] cuePrimaryPos(CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      return cue == null ? null : RevchiRelayPositions.of(cue).primary();
   }

   @Nullable
   private static double[] cueRecipientWrist(double t, CloverMoveMotion.Context ctx, boolean released) {
      SkillCueState cue = ctx.kitInstance();
      if (cue == null) {
         return null;
      } else {
         double sampleTick = released ? ctx.start() : ctx.start() + t;
         CloverMoveCore.Frame posed = ctx.recipientFrame("wrist_r", sampleTick);
         if (posed != null && !released) {
            return posed.at();
         } else {
            double[] feet;
            if (released) {
               feet = RevchiRelayPositions.of(cue).end();
               if (feet == null) {
                  feet = ctx.anchor("target_feet", ctx.start());
               }

               if (posed != null) {
                  double[] liveFeet = ctx.anchor("target_feet", sampleTick);
                  double dist = CloverMoveCore.hypot(liveFeet[0] - feet[0], liveFeet[1] - feet[1], liveFeet[2] - feet[2]);
                  if (dist < 0.35) {
                     return posed.at();
                  }
               }
            } else {
               feet = ctx.anchor("target_feet", sampleTick);
            }

            CloverSkillKitLink.RigPoint rigPoint = CloverSkillKitLink.RIG_POINTS.get("wrist_r");
            return CloverSkillKitLink.restRigFrame(feet, -Math.toRadians(cue.yaw()), rigPoint).at();
         }
      }
   }

   private static double smooth(double x) {
      double t = Math.max(0.0, Math.min(1.0, x));
      return t * t * (3.0 - 2.0 * t);
   }

   private static double[] unit(double x, double y, double z) {
      double l = CloverMoveCore.hypot(x, y, z);
      if (l == 0.0) {
         l = 1.0;
      }

      return new double[]{x / l, y / l, z / l};
   }

   private static RevchiIronChainMotion.Geom geom(RevchiIronChainMotion.Chain c) {
      double az = (c.side > 0.0 ? c.azA : 360.0 - c.azA) * (Math.PI / 180.0);
      double[] g = new double[]{c.rA * StrictMath.sin(az), 0.0, c.rA * StrictMath.cos(az)};
      double phi1 = 390.0;
      double best = 9.0;

      for (double p = 390.0; p < 750.0; p += 0.5) {
         double px = (0.58 + c.off) * StrictMath.sin(p * (Math.PI / 180.0));
         double pz = (0.32 + c.off) * StrictMath.cos(p * (Math.PI / 180.0));
         double tx = 0.58 * StrictMath.cos(p * (Math.PI / 180.0));
         double tz = -0.32 * StrictMath.sin(p * (Math.PI / 180.0));
         double dx = g[0] - px;
         double dz = g[2] - pz;
         double cr = Math.abs(tx * dz - tz * dx) / (CloverMoveCore.hypot(tx, tz) * CloverMoveCore.hypot(dx, dz));
         if (tx * dx + tz * dz > 0.0 && cr < best) {
            best = cr;
            phi1 = p;
         }
      }

      double w0 = curveLength(c, g, phi1, 1.3);
      double t1 = w0 / 1.3;
      double ts = t1 + 1.0;
      double lt = 9.625 - curveLength(c, g, phi1, 1.0);
      double dB = lt - 0.26;
      double sb = c.y0 / dB;
      double cb = Math.sqrt(Math.max(0.0, 1.0 - sb * sb));
      double azB = (c.side > 0.0 ? c.azB : 360.0 - c.azB) * (Math.PI / 180.0);
      double[] dirB = new double[]{StrictMath.sin(azB) * cb, -sb, StrictMath.cos(azB) * cb};
      return new RevchiIronChainMotion.Geom(c, g, phi1, w0, t1, ts, ts + 4.0, lt, dirB, new double[]{0.58 + c.off + dirB[0] * dB, 0.0, dirB[2] * dB});
   }

   private static double[][] curve(RevchiIronChainMotion.Chain c, double[] g, double phi1, double rho) {
      int n = (int)Math.ceil((phi1 - 90.0) / 3.0);
      double[][] pts = new double[n + 3][];

      for (int j = 0; j <= n; j++) {
         double p = (90.0 + (phi1 - 90.0) * j / n) * (Math.PI / 180.0);
         pts[j] = new double[]{(0.58 * rho + c.off) * StrictMath.sin(p), c.y0 + (c.y1 - c.y0) * j / n, (0.32 * rho + c.off) * StrictMath.cos(p)};
      }

      double[] d = unit(g[0] - pts[n][0], g[1] - pts[n][1], g[2] - pts[n][2]);
      pts[n + 1] = g;
      pts[n + 2] = new double[]{g[0] + d[0] * 0.26, g[1] + d[1] * 0.26, g[2] + d[2] * 0.26};
      return pts;
   }

   private static double curveLength(RevchiIronChainMotion.Chain c, double[] g, double phi1, double rho) {
      double[][] pts = curve(c, g, phi1, rho);
      double l = 0.0;

      for (int j = 1; j < pts.length; j++) {
         double[] a = pts[j - 1];
         double[] b = pts[j];
         l += CloverMoveCore.hypot(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
      }

      return l;
   }

   private static double sigma(int c, double tb) {
      RevchiIronChainMotion.Geom g = GEOM[c];
      if (tb <= g.t1) {
         return Math.min(1.3 * tb, g.w0);
      } else {
         return tb <= g.ts ? g.w0 : curveLength(g.c, g.g, g.phi1, 1.3 + -0.30000000000000004 * smooth((tb - g.ts) / 4.0));
      }
   }

   public static double[] stakeAt(int c, int e) {
      RevchiIronChainMotion.Geom g = GEOM[c];
      double[] p = e != 0 ? g.b : g.g;
      return new double[]{g.c.side * p[0], 0.0, p[2]};
   }

   public static double landA(int c) {
      return GEOM[c].t1;
   }

   public static double swingAt(int c) {
      return GEOM[c].ts;
   }

   public static double landB(int c) {
      return GEOM[c].tt;
   }

   private static double shiver(double dt, double amp) {
      return dt < 0.0 ? 0.0 : amp * StrictMath.exp(-dt / 2.4) * StrictMath.cos(2.7 * dt);
   }

   public static double[] bindAt(int c, double s, double g0, double rel, double lag) {
      RevchiIronChainMotion.Geom g = GEOM[c];
      double tb = Math.min(g0, rel) - c * 1.5;
      double rho = 1.3 + -0.30000000000000004 * smooth((tb - g.ts) / 4.0);
      double[][] pts = curve(g.c, g.g, g.phi1, rho);
      double[] cum = new double[pts.length];

      for (int j = 1; j < pts.length; j++) {
         double[] a = pts[j - 1];
         double[] b = pts[j];
         cum[j] = cum[j - 1] + CloverMoveCore.hypot(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
      }

      double w = sigma(c, tb) - s;
      double[] p;
      if (w >= 0.0) {
         int j = 1;

         while (j < cum.length - 1 && cum[j] < w) {
            j++;
         }

         double[] a = pts[j - 1];
         double[] b = pts[j];
         double span = cum[j] - cum[j - 1];
         double f = Math.max(0.0, Math.min(1.0, (w - cum[j - 1]) / (span == 0.0 ? 1.0 : span)));
         p = new double[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
         if (j >= pts.length - 2 && tb >= g.t1) {
            int n = pts.length;
            double q = Math.max(0.0, Math.min(1.0, (w - cum[n - 3]) / (cum[n - 2] - cum[n - 3])));
            double k = StrictMath.sin(Math.PI * q)
               * (shiver(tb - g.t1, 0.09) + shiver(tb - g.tt, 0.06) + shiver(g0 - TUGS[0], 0.05) + shiver(g0 - TUGS[1], 0.05));
            p[1] += k;
         }
      } else {
         double r = -w;
         double u = (tb - g.ts) / 4.0;
         int steps = 10;
         double[] e0 = pts[0];
         p = new double[]{e0[0], e0[1], e0[2]};

         for (int j = 0; j < steps; j++) {
            double rr = (j + 0.5) * r / steps;
            double e = u <= 0.0 ? 0.0 : smooth(1.4 * u - 0.4 * rr / g.lt);
            double lift = 1.1 * StrictMath.sin(Math.PI * e);
            double[] d = unit(g.dirB[0] * e + 0.5 * lift, g.dirB[1] * e + lift, 1.0 - e + g.dirB[2] * e);
            p[0] += d[0] * r / steps;
            p[1] += d[1] * r / steps;
            p[2] += d[2] * r / steps;
         }

         if (tb >= g.tt) {
            p[1] += StrictMath.sin(Math.PI * Math.min(1.0, r / g.lt)) * (shiver(tb - g.tt, 0.09) + shiver(g0 - TUGS[0], 0.05) + shiver(g0 - TUGS[1], 0.05));
         }
      }

      if (g0 > rel) {
         double t = Math.max(0.0, g0 - rel - 3.0 * lag);
         double h = CloverMoveCore.hypot(p[0], p[2]);
         double out = 0.16 * smooth(t / 4.0) * Math.max(0.0, 1.0 - h / 1.2);
         double hSafe = h == 0.0 ? 1.0 : h;
         p = new double[]{p[0] * (1.0 + out / hSafe), Math.max(0.05, p[1] - 0.045 * t * t), p[2] * (1.0 + out / hSafe)};
      }

      return new double[]{g.c.side * p[0], Math.max(-0.4, p[1]), p[2]};
   }

   public static double[] bindAt(int c, double s, double g0) {
      return bindAt(c, s, g0, 1.0E9, 0.0);
   }

   static double[] spineTop(CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame f = ctx.frame("book", ctx.beat("travel"));
      double[] out = new double[3];

      for (int k = 0; k < 3; k++) {
         out[k] = f.at()[k] + f.up()[k] * 0.24 - f.forward()[k] * 0.05;
      }

      return out;
   }

   private static double[] horizontalTowardCaster(double[] feet) {
      double h = Math.hypot(feet[0], feet[2]);
      return h > 1.0E-6 ? new double[]{-feet[0] / h, -feet[2] / h} : new double[]{0.0, 1.0};
   }

   private static RevchiIronChainMotion.Flight flight(CloverMoveMotion.Context ctx, int index, double tick) {
      RevchiIronChainMotion.Chain c = CHAINS[index];
      double sampleTick = Math.min(tick, ctx.beat("impact") + 2.0);
      double[] feet = ctx.anchor("target_feet", sampleTick);
      double[] launchFeet = ctx.anchor("target_feet", ctx.beat("travel"));
      double bendX = feet[0] - launchFeet[0];
      double bendZ = feet[2] - launchFeet[2];
      double[] toward = horizontalTowardCaster(feet);
      double tx = toward[0];
      double tz = toward[1];
      double rz = -tx;
      double sideOff = c.side * (0.754 + c.off);
      double[] e = new double[]{feet[0] + tz * sideOff, feet[1] + c.y0, feet[2] + rz * sideOff};
      double[] p0 = spineTop(ctx);
      double span = CloverMoveCore.hypot(e[0] - p0[0], e[1] - p0[1], e[2] - p0[2]);
      double ls = Math.max(0.4, Math.min(3.0, span - 3.5));
      double[] p3 = new double[]{e[0] + tx * ls, e[1], e[2] + tz * ls};
      double d = CloverMoveCore.hypot(p3[0] - p0[0], p3[1] - p0[1], p3[2] - p0[2]);
      double m = Math.min(1.0, d / 4.0);
      double[] p1 = new double[]{p0[0] + c.fan * m, p0[1] + 0.7 * c.rise * m, p0[2] - 2.0 * m};
      double[] p2 = new double[]{p3[0] + tx * 0.45 * d - bendX * 0.45, p3[1], p3[2] + tz * 0.45 * d - bendZ * 0.45};
      double[] s = new double[33];
      RevchiIronChainMotion.Flight f = new RevchiIronChainMotion.Flight(p0, p1, p2, p3, e, tx, tz, s, 0.0, 0.0);
      double[] a = p0;

      for (int j = 1; j <= 32; j++) {
         double[] q = f.bez(j / 32.0);
         s[j] = s[j - 1] + CloverMoveCore.hypot(q[0] - a[0], q[1] - a[1], q[2] - a[2]);
         a = q;
      }

      return new RevchiIronChainMotion.Flight(p0, p1, p2, p3, e, tx, tz, s, s[32], s[32] + ls);
   }

   private static double tipQ(double tick, CloverMoveMotion.Context ctx, int c, RevchiIronChainMotion.Flight f) {
      double travel = ctx.beat("travel");
      double release = ctx.beat("release");
      double t = travel + c * 1.5;
      double i = ctx.beat("impact") + c * 1.5;
      if (tick <= t) {
         return 1.6875 * smooth((tick - release - c) / (travel - release - 2.0));
      } else {
         return tick <= i ? 1.6875 + (f.l - 1.6875) * StrictMath.pow((tick - t) / (i - t), 0.85) : f.l + sigma(c, tick - i);
      }
   }

   private static double encounterTipQ(double tick, CloverMoveMotion.Context ctx, int c, RevchiIronChainMotion.Flight f) {
      CloverRevchiKit.MoveSpec b = CloverRevchiKit.binding();
      double travel = b.encounterCommit();
      double release = ctx.beat("release");
      double t = travel + c * 1.5;
      double i = b.encounterImpact() + c * 1.5;
      if (tick <= t) {
         return 1.6875 * smooth((tick - release - c) / (travel - release - 2.0));
      } else {
         return tick <= i ? 1.6875 + (f.l - 1.6875) * StrictMath.pow((tick - t) / (i - t), 1.4) : f.l + sigma(c, tick - i);
      }
   }

   static RevchiEncounterChains.Strand encounterStrand(CloverMoveMotion.Context ctx, int index) {
      RevchiIronChainMotion.Flight f = flight(ctx, index, ctx.beat("impact"));
      RevchiIronChainMotion.Geom g = GEOM[index];
      double[][] wrap = curve(g.c, g.g, g.phi1, 1.3);
      double[] feet = ctx.anchor("target_feet", ctx.beat("impact"));
      double[] lengths = new double[wrap.length];

      for (int j = 1; j < wrap.length; j++) {
         double[] a = wrap[j - 1];
         double[] b = wrap[j];
         lengths[j] = lengths[j - 1] + CloverMoveCore.hypot(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
      }

      return new RevchiEncounterChains.Strand(q -> {
         if (q <= f.l) {
            return f.at(q);
         } else {
            double d = q - f.l;
            int jx = 1;

            while (jx < lengths.length - 1 && lengths[jx] < d) {
               jx++;
            }

            double u = Math.min(1.0, (d - lengths[jx - 1]) / (lengths[jx] - lengths[jx - 1]));
            double[] out = new double[3];

            for (int k = 0; k < 3; k++) {
               double p = wrap[jx - 1][k] + (wrap[jx][k] - wrap[jx - 1][k]) * u;
               out[k] = feet[k] + (k == 0 ? g.c.side * p : p);
            }

            return out;
         }
      }, age -> encounterTipQ(age, ctx, index, f), f.l + 2.6, new RevchiEncounterChains.Pieces(0.4375, 1.25, 7, 1.0, 1));
   }

   static double[] lash(double t, CloverMoveMotion.Context ctx) {
      int c = (int)ctx.params().num("c", 0.0);
      int k = (int)ctx.params().num("k", 0.0);
      double tick = ctx.start() + t;
      RevchiIronChainMotion.Flight f = flight(ctx, c, tick);
      double q = tipQ(tick, ctx, c, f);
      double front = k != 0 ? 0.4375 + k * 4 * 0.3125 : 0.0;
      double rear = 0.4375 + (k + 1) * 4 * 0.3125;
      return (k == 0 || !(q - rear < 0.0)) && !(q - front >= f.l) ? f.at(q - (front + rear) / 2.0) : null;
   }

   static double[] stake(double t, CloverMoveMotion.Context ctx) {
      double[] feet = ctx.anchor("target_feet", ctx.start() + t);
      double[] p = stakeAt((int)ctx.params().num("c", 0.0), (int)ctx.params().num("e", 0.0));
      double[] toward = horizontalTowardCaster(feet);
      double tx = toward[0];
      double tz = toward[1];
      return new double[]{feet[0] + tz * p[0] + tx * p[2], feet[1] + p[1], feet[2] - tx * p[0] + tz * p[2]};
   }

   static double[] landing(double t, CloverMoveMotion.Context ctx) {
      double g = ctx.start() + t - ctx.beat("impact");
      double[] feet = ctx.anchor("target_feet", ctx.start() + t);
      double[] best = null;
      double[] first = null;
      double when = -1.0E9;
      double firstAt = 1.0E9;

      for (int c = 0; c < CHAINS.length; c++) {
         for (int e = 0; e < 2; e++) {
            double at = c * 1.5 + (e != 0 ? GEOM[c].tt : GEOM[c].t1);
            if (at <= g + 1.0E-6 && at > when) {
               when = at;
               best = stakeAt(c, e);
            }

            if (at < firstAt) {
               firstAt = at;
               first = stakeAt(c, e);
            }
         }
      }

      double[] p = best != null ? best : first;
      double[] toward = horizontalTowardCaster(feet);
      double tx = toward[0];
      double tz = toward[1];
      return new double[]{feet[0] + tz * p[0] + tx * p[2], feet[1] + p[1] + 0.05, feet[2] - tx * p[0] + tz * p[2]};
   }

   private static double[] unitXZ(double dx, double dz) {
      double len = Math.sqrt(dx * dx + dz * dz);
      double inv = 1.0 / (len == 0.0 ? 1.0 : len);
      return new double[]{dx * inv, 0.0, dz * inv};
   }

   private static double distance3(double[] a, double[] b) {
      return CloverMoveCore.hypot(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
   }

   private static boolean validWarningAge(RevchiIronChainMotion.RelayRow warn, double t) {
      return warn != null && t >= 0.0 && t < warn.impactAt - warn.start;
   }

   public static double[] relayWarningGround(double t, RevchiIronChainMotion.RelayRow warn) {
      return validWarningAge(warn, t) ? (double[])warn.pos.clone() : null;
   }

   static double[] relayLead(RevchiIronChainMotion.RelayRow warn, double age) {
      double[] origin = warn.origin;
      double[] target = warn.pos;
      int chain = 0;
      int end = 0;
      double distance = Double.POSITIVE_INFINITY;

      for (int i = 0; i < CHAINS.length; i++) {
         for (int e = 0; e < 2; e++) {
            double[] at = stakeAt(i, e);
            double dx = origin[0] + at[0] - target[0];
            double dz = origin[2] + at[2] - target[2];
            double d = Math.hypot(dx, dz) + 1.8 * Math.max(0.0, -dz - 0.3);
            if (d < distance) {
               distance = d;
               chain = i;
               end = e;
            }
         }
      }

      double local = age - chain * 1.5;
      double[] lead;
      if (local >= (end != 0 ? landB(chain) : landA(chain))) {
         lead = stakeAt(chain, end);
         lead[1] = 0.09;
      } else if (local < 0.0) {
         lead = bindAt(0, Math.max(0.21875, sigma(0, age) - 0.21875), age);
      } else {
         double entry = Math.max(0.21875, sigma(chain, local) - 0.21875);
         double along = end != 0 ? entry + (9.40625 - entry) * smooth((local - swingAt(chain)) / 4.0) : 0.21875;
         lead = bindAt(chain, along, age);
         lead[1] = Math.max(0.09, lead[1]);
      }

      return new double[]{lead[0] + origin[0], lead[1] + origin[1], lead[2] + origin[2]};
   }

   public static double[] relayDeparture(double t, RevchiIronChainMotion.RelayRow warn) {
      return validWarningAge(warn, t) ? relayLead(warn, t) : null;
   }

   private static RevchiIronChainMotion.WarningRoute warningRoute(RevchiIronChainMotion.RelayRow warn, double t) {
      double[] start = relayLead(warn, t);
      double[] target = warn.pos;
      double[] towardSource = unitXZ(start[0] - target[0], start[2] - target[2]);
      double[] rim = new double[]{target[0] + towardSource[0] * warn.radius * 0.88, target[1] + 0.11, target[2] + towardSource[2] * warn.radius * 0.88};
      double[] delta = new double[]{rim[0] - start[0], rim[1] - start[1], rim[2] - start[2]};
      double[] side = delta[0] == 0.0 && delta[2] == 0.0 ? new double[]{1.0, 0.0, 0.0} : unitXZ(-delta[2], delta[0]);
      double away = side[0] * (start[0] + delta[0] * 0.5 - warn.origin[0]) + side[2] * (start[2] + delta[2] * 0.5 - warn.origin[2]);
      double growth = Math.min(0.98, 0.08 + 0.92 * (t / (warn.impactAt - warn.start)));
      double bendSign = away < 0.0 ? -0.29 : 0.29;
      RevchiIronChainMotion.CurvePoint at = u -> {
         double arch = StrictMath.sin(Math.PI * u);
         double bend = bendSign * arch;
         return new double[]{start[0] + delta[0] * u + side[0] * bend, start[1] + delta[1] * u + 0.48 * arch, start[2] + delta[2] * u + side[2] * bend};
      };
      return new RevchiIronChainMotion.WarningRoute(at, growth);
   }

   public static double[] relayWarningHead(double t, RevchiIronChainMotion.RelayRow warn) {
      if (!validWarningAge(warn, t)) {
         return null;
      } else {
         RevchiIronChainMotion.WarningRoute route = warningRoute(warn, t);
         return route.at.at(route.growth);
      }
   }

   public static double[] relayWarningHeadDirection(double t, RevchiIronChainMotion.RelayRow warn) {
      if (!validWarningAge(warn, t)) {
         return null;
      } else {
         RevchiIronChainMotion.WarningRoute route = warningRoute(warn, t);
         double[] behind = route.at.at(route.growth - 0.015);
         double[] ahead = route.at.at(route.growth + 0.015);
         return new double[]{ahead[0] - behind[0], ahead[1] - behind[1], ahead[2] - behind[2]};
      }
   }

   private static double[] warningRearDirection(RevchiIronChainMotion.RelayRow warn, double[] casterPos) {
      double[] toward = unit(casterPos[0] - warn.pos[0], 0.0, casterPos[2] - warn.pos[2]);
      double[] side = new double[]{toward[2], 0.0, -toward[0]};
      double out = side[0] * (warn.pos[0] - warn.origin[0]) + side[2] * (warn.pos[2] - warn.origin[2]) >= 0.0 ? 1.0 : -1.0;
      double c = StrictMath.cos(0.51);
      double s = StrictMath.sin(0.51);
      return new double[]{toward[0] * c + side[0] * out * s, toward[1] * c + side[1] * out * s, toward[2] * c + side[2] * out * s};
   }

   private static double[] warningRearBase(RevchiIronChainMotion.RelayRow warn, double[] casterPos) {
      double[] dir = warningRearDirection(warn, casterPos);
      return new double[]{warn.pos[0] + warn.radius * 0.7 * dir[0], warn.pos[1] + warn.radius * 0.7 * dir[1], warn.pos[2] + warn.radius * 0.7 * dir[2]};
   }

   public static double[] relayWarningRear(double t, RevchiIronChainMotion.RelayRow warn, double[] casterPos) {
      return validWarningAge(warn, t) ? warningRearBase(warn, casterPos) : null;
   }

   public static double[] relayWarningRearDirection(double t, RevchiIronChainMotion.RelayRow warn, double[] casterPos) {
      return validWarningAge(warn, t) ? warningRearDirection(warn, casterPos) : null;
   }

   private static double warningAgeAtMiss(RevchiIronChainMotion.RelayRow row) {
      return Math.max(0.0, Math.min(row.from, row.impactAt) - row.start);
   }

   private static double[] missedWarningRim(RevchiIronChainMotion.RelayRow row, boolean early) {
      if (row == null) {
         return null;
      } else {
         boolean wasEarly = warningAgeAtMiss(row) < 0.78 * (row.impactAt - row.start);
         return wasEarly == early ? (double[])row.pos.clone() : null;
      }
   }

   public static double[] relayMissGround(RevchiIronChainMotion.RelayRow row) {
      return missedWarningRim(row, false);
   }

   public static double[] relayMissRingEarly(RevchiIronChainMotion.RelayRow row) {
      return missedWarningRim(row, true);
   }

   public static double[] relayMissRear(RevchiIronChainMotion.RelayRow row, double[] casterPos) {
      return row != null ? warningRearBase(row, casterPos) : null;
   }

   public static double[] relayMissRearDirection(RevchiIronChainMotion.RelayRow row, double[] casterPos) {
      return row != null ? warningRearDirection(row, casterPos) : null;
   }

   public static double relayMissRearScale(RevchiIronChainMotion.RelayRow row) {
      if (row == null) {
         return 0.0;
      } else {
         double age = Math.min(5.0, warningAgeAtMiss(row));
         int lower = (int)Math.floor(age);
         double[] scale = new double[]{0.0, 0.12, 0.37, 0.66, 0.89, 1.0};
         return scale[lower] + (scale[Math.min(5, lower + 1)] - scale[lower]) * (age - lower);
      }
   }

   public static double relayMissDissolve(double t) {
      double u = Math.min(1.0, Math.max(0.0, (t - 6.0) / 10.0));
      return u * u * (3.0 - 2.0 * u);
   }

   public static double relaySpentRing(double t) {
      return smooth(t / 4.0);
   }

   private static RevchiIronChainMotion.Piece pieceOnRoute(RevchiIronChainMotion.CurvePoint at, int k, double pitch, int limit, double growth) {
      int units = 12;
      double[][] points = new double[units + 1][];
      double[] lengths = new double[units + 1];

      for (int i = 0; i <= units; i++) {
         points[i] = at.at((double)i / units);
         if (i > 0) {
            lengths[i] = lengths[i - 1] + distance3(points[i - 1], points[i]);
         }
      }

      double length = lengths[units];
      if (length < 0.01) {
         return null;
      } else {
         int count = Math.max(1, Math.min(limit, (int)Math.ceil(length / pitch)));
         if (k >= count) {
            return null;
         } else {
            double[] mid = chordAt(at, lengths, units, length, (k + 0.5) / count);
            double midU = chordU(lengths, units, length, (k + 0.5) / count);
            if (midU > growth) {
               return null;
            } else {
               double[] a = chordAt(at, lengths, units, length, (double)k / count);
               double[] b = chordAt(at, lengths, units, length, (double)(k + 1) / count);
               return new RevchiIronChainMotion.Piece(mid, new double[]{b[0] - a[0], b[1] - a[1], b[2] - a[2]}, midU);
            }
         }
      }
   }

   private static double chordU(double[] lengths, int units, double length, double q) {
      double d = Math.min(length, Math.max(0.0, q * length));
      int j = 1;

      while (j < units && lengths[j] < d) {
         j++;
      }

      double span = lengths[j] - lengths[j - 1];
      return (j - 1 + (d - lengths[j - 1]) / (span == 0.0 ? 1.0 : span)) / units;
   }

   private static double[] chordAt(RevchiIronChainMotion.CurvePoint at, double[] lengths, int units, double length, double q) {
      return at.at(chordU(lengths, units, length, q));
   }

   private static RevchiIronChainMotion.Piece warningPiece(double t, RevchiIronChainMotion.RelayRow warn, int k) {
      if (!validWarningAge(warn, t)) {
         return null;
      } else {
         RevchiIronChainMotion.WarningRoute route = warningRoute(warn, t);
         return pieceOnRoute(route.at, k, 0.247, 16, route.growth);
      }
   }

   public static double[] relayDash(double t, RevchiIronChainMotion.RelayRow warn, int k) {
      RevchiIronChainMotion.Piece p = warningPiece(t, warn, k);
      return p != null ? p.pos : null;
   }

   public static double[] relayDashDirection(double t, RevchiIronChainMotion.RelayRow warn, int k) {
      RevchiIronChainMotion.Piece p = warningPiece(t, warn, k);
      return p != null ? p.direction : null;
   }

   private static RevchiIronChainMotion.Piece missedWarningPiece(RevchiIronChainMotion.RelayRow row, boolean dash, int k) {
      if (row == null) {
         return null;
      } else {
         RevchiIronChainMotion.WarningRoute route = warningRoute(row, warningAgeAtMiss(row));
         if (dash) {
            return pieceOnRoute(route.at, k, 0.247, 16, route.growth);
         } else {
            double[] behind = route.at.at(route.growth - 0.015);
            double[] ahead = route.at.at(route.growth + 0.015);
            return new RevchiIronChainMotion.Piece(
               route.at.at(route.growth), new double[]{ahead[0] - behind[0], ahead[1] - behind[1], ahead[2] - behind[2]}, route.growth
            );
         }
      }
   }

   private static double[] fallenWarningPiece(double t, RevchiIronChainMotion.RelayRow row, boolean dash, int k) {
      RevchiIronChainMotion.Piece piece = missedWarningPiece(row, dash, k);
      if (piece == null) {
         return null;
      } else {
         double[] p = (double[])piece.pos.clone();
         double d0 = Math.hypot(p[0] - row.origin[0], p[2] - row.origin[2]);
         double d1 = Math.hypot(p[0] - row.pos[0], p[2] - row.pos[2]);
         double u = d0 / (d0 + d1 == 0.0 ? 1.0 : d0 + d1);
         double ground = row.origin[1] + (row.pos[1] - row.origin[1]) * u + (dash ? 0.044 : 0.072);
         int index = dash ? k : 1;
         double impulse = 0.035 + index % 3 * 0.011;
         double gravity = 0.023;
         double land = (impulse + Math.sqrt(impulse * impulse + 4.0 * gravity * Math.max(0.0, p[1] - ground))) / (2.0 * gravity);
         double elapsed = Math.min(t, land);
         double[] away = unit(p[0] - row.pos[0], 0.0, p[2] - row.pos[2]);
         double drift = 0.023 + 0.004 * (index % 4);
         p[0] += away[0] * drift * elapsed;
         p[2] += away[2] * drift * elapsed;
         p[1] = Math.max(Math.min(p[1], ground), p[1] + impulse * elapsed - gravity * elapsed * elapsed);
         return p;
      }
   }

   public static double[] relayMissHead(double t, RevchiIronChainMotion.RelayRow row) {
      return fallenWarningPiece(t, row, false, 0);
   }

   public static double[] relayMissDash(double t, RevchiIronChainMotion.RelayRow row, int k) {
      return fallenWarningPiece(t, row, true, k);
   }

   public static double[] relayMissHeadDirection(RevchiIronChainMotion.RelayRow row) {
      RevchiIronChainMotion.Piece p = missedWarningPiece(row, false, 0);
      return p != null ? p.direction : null;
   }

   public static double[] relayMissDashDirection(RevchiIronChainMotion.RelayRow row, int k) {
      RevchiIronChainMotion.Piece p = missedWarningPiece(row, true, k);
      return p != null ? p.direction : null;
   }

   private static RevchiIronChainMotion.CurvePoint seatedRoute(RevchiIronChainMotion.RelayRow row, double[] wrist) {
      double[] stake = relayLead(row, row.impactAt - row.start);
      double[] delta = new double[]{wrist[0] - stake[0], wrist[1] - stake[1], wrist[2] - stake[2]};
      return u -> new double[]{stake[0] + delta[0] * u, stake[1] + delta[1] * u - 0.072 * StrictMath.sin(Math.PI * u), stake[2] + delta[2] * u};
   }

   private static RevchiIronChainMotion.Piece seatedPiece(RevchiIronChainMotion.RelayRow row, double[] wrist, int k, int parity) {
      return row != null && wrist != null ? pieceOnRoute(seatedRoute(row, wrist), 2 * k + parity, 0.286, 32, 1.0) : null;
   }

   public static double[] relayLink(RevchiIronChainMotion.RelayRow row, double[] wrist, int k, int parity) {
      RevchiIronChainMotion.Piece p = seatedPiece(row, wrist, k, parity);
      return p != null ? p.pos : null;
   }

   public static double[] relayLinkDirection(RevchiIronChainMotion.RelayRow row, double[] wrist, int k, int parity) {
      RevchiIronChainMotion.Piece p = seatedPiece(row, wrist, k, parity);
      return p != null ? p.direction : null;
   }

   public static double[] relayBodyBase(double t, RevchiIronChainMotion.RelayRow row, double[] targetFeetNow) {
      if (row == null) {
         return null;
      } else if (row.endPos == null) {
         return targetFeetNow != null ? (double[])targetFeetNow.clone() : null;
      } else {
         double x = row.endPos[0];
         double y = row.endPos[1];
         double z = row.endPos[2];
         return new double[]{x, Math.max(row.endGroundY, y - 0.025 * t * t), z};
      }
   }

   private static double[] exchangeSeat(double t, RevchiIronChainMotion.RelayRow row, boolean released, double[] wrist, double[] targetFeetNow) {
      double[] feet = relayBodyBase(released ? 0.0 : t, row, targetFeetNow);
      return new double[]{wrist[0], feet[1] + 0.57, wrist[2]};
   }

   private static RevchiIronChainMotion.Piece exchangeRoute(
      double t, RevchiIronChainMotion.RelayRow row, int k, double baseHold, boolean released, double[] wrist, double[] primaryPos, double[] targetFeetNow
   ) {
      if (row != null && wrist != null) {
         double age = released ? row.tick - row.impactAt : t;
         double travel = (age - (baseHold - 10.0) - k * 0.88) / 10.0;
         if (travel < 0.0) {
            return null;
         } else {
            double[] primary = primaryPos != null ? primaryPos : row.origin;
            double u = smooth(travel);
            double arc = StrictMath.sin(Math.PI * u);
            double angle = k * Math.PI / 3.0 + 0.6;
            double radius = 0.38 + 0.15 * (1.0 - u);
            double[] belt = exchangeSeat(t, row, released, wrist, targetFeetNow);
            double[] seat = new double[]{belt[0] + StrictMath.cos(angle) * radius, belt[1] + k * 0.036, belt[2] + StrictMath.sin(angle) * radius};
            double[] from = new double[]{primary[0], primary[1] + 1.34, primary[2]};
            double[] point = new double[]{
               from[0] + (seat[0] - from[0]) * u, from[1] + (seat[1] - from[1]) * u + 2.38 * arc, from[2] + (seat[2] - from[2]) * u + 0.36 * arc
            };
            double[] direction = unit(seat[0] - from[0], seat[1] - from[1] + 7.476990515543707 * StrictMath.cos(Math.PI * u), seat[2] - from[2]);
            double cinch = smooth((travel - 0.7) / 0.3);
            double[] tangent = new double[]{-StrictMath.sin(angle), 0.14, StrictMath.cos(angle)};
            double[] dir = unit(
               direction[0] + (tangent[0] - direction[0]) * cinch,
               direction[1] + (tangent[1] - direction[1]) * cinch,
               direction[2] + (tangent[2] - direction[2]) * cinch
            );
            return new RevchiIronChainMotion.Piece(released ? slackPoint(row, wrist, point, u, t) : point, dir, u);
         }
      } else {
         return null;
      }
   }

   public static double[] exchangeIron(
      double t, RevchiIronChainMotion.RelayRow row, int k, double baseHold, boolean released, double[] wrist, double[] primaryPos, double[] targetFeetNow
   ) {
      RevchiIronChainMotion.Piece p = exchangeRoute(t, row, k, baseHold, released, wrist, primaryPos, targetFeetNow);
      return p != null ? p.pos : null;
   }

   public static double[] exchangeDirection(
      double t, RevchiIronChainMotion.RelayRow row, int k, double baseHold, boolean released, double[] wrist, double[] primaryPos, double[] targetFeetNow
   ) {
      RevchiIronChainMotion.Piece p = exchangeRoute(t, row, k, baseHold, released, wrist, primaryPos, targetFeetNow);
      return p != null ? p.direction : null;
   }

   public static double exchangeLockScale(double t, RevchiIronChainMotion.RelayRow row, double baseHold, boolean released) {
      if (row == null) {
         return 0.0;
      } else {
         double age = released ? row.tick - row.impactAt : t;
         double built = smooth((age - baseHold + 4.0) / 3.0);
         double cinch = smooth((age - baseHold) / 3.0);
         return (1.7 - 0.55 * cinch) * built;
      }
   }

   public static double[] exchangeLock(double t, RevchiIronChainMotion.RelayRow row, double baseHold, boolean released, double[] wrist, double[] targetFeetNow) {
      if (exchangeLockScale(t, row, baseHold, released) != 0.0 && wrist != null) {
         double[] seat = exchangeSeat(t, row, released, wrist, targetFeetNow);
         return released ? slackPoint(row, wrist, seat, 1.0, t) : seat;
      } else {
         return null;
      }
   }

   public static double[] relaySplit(double t, RevchiIronChainMotion.RelayRow row, double[] releaseWrist) {
      return row != null && releaseWrist != null ? slackPoint(row, releaseWrist, releaseWrist, 1.0, t) : null;
   }

   static double[] slackPoint(RevchiIronChainMotion.RelayRow row, double[] wrist, double[] p, double u, double t) {
      if (t <= 0.0) {
         return (double[])p.clone();
      } else {
         double[] feet = row.endPos != null ? row.endPos : row.pos;
         double[] outward = unit(wrist[0] - feet[0], 0.0, wrist[2] - feet[2]);
         double[] side = new double[]{outward[2], 0.0, -outward[0]};
         double lift = 1.0 - Math.pow(1.0 - Math.min(1.0, t / 5.0), 2.0);
         double slip = lift * (0.13 + 0.72 * u);
         double ripple = 0.16 * StrictMath.sin((Math.PI * 2) * u) * smooth(t / 7.0);
         double floor = row.origin[1] + (row.endGroundY - row.origin[1]) * u;
         double y = Math.max(floor + 0.065, p[1] + 0.035 * t * u - 0.026 * t * t * (1.0 + 0.45 * StrictMath.sin(Math.PI * u)));
         double x = p[0] + outward[0] * slip + side[0] * ripple;
         double z = p[2] + outward[2] * slip + side[2] * ripple;
         double dx = x - feet[0];
         double dz = z - feet[2];
         double radius = Math.hypot(dx, dz);
         double clear = Math.max(0.0, 0.72 - radius) * smooth(t / 3.0) * smooth((1.4 - y + feet[1]) / 0.4);
         double rx = radius > 0.001 ? dx / radius : outward[0];
         double rz = radius > 0.001 ? dz / radius : outward[2];
         return new double[]{x + rx * clear, y, z + rz * clear};
      }
   }

   private static RevchiIronChainMotion.Piece loosePiece(double t, RevchiIronChainMotion.RelayRow row, double[] releaseWrist, int k, int parity) {
      if (row != null && releaseWrist != null) {
         RevchiIronChainMotion.CurvePoint route = seatedRoute(row, releaseWrist);
         RevchiIronChainMotion.Piece initial = pieceOnRoute(route, 2 * k + parity, 0.286, 32, 1.0);
         if (initial != null && !(t <= 0.0)) {
            double u = initial.fraction;
            double before = Math.max(0.0, u - 0.015);
            double after = Math.min(1.0, u + 0.015);
            double[] a = slackPoint(row, releaseWrist, route.at(before), before, t);
            double[] b = slackPoint(row, releaseWrist, route.at(after), after, t);
            return new RevchiIronChainMotion.Piece(slackPoint(row, releaseWrist, initial.pos, u, t), new double[]{b[0] - a[0], b[1] - a[1], b[2] - a[2]}, u);
         } else {
            return initial;
         }
      } else {
         return null;
      }
   }

   public static double[] relayLooseLink(double t, RevchiIronChainMotion.RelayRow row, double[] releaseWrist, int k, int parity) {
      RevchiIronChainMotion.Piece p = loosePiece(t, row, releaseWrist, k, parity);
      return p != null ? p.pos : null;
   }

   public static double[] relayLooseDirection(double t, RevchiIronChainMotion.RelayRow row, double[] releaseWrist, int k, int parity) {
      RevchiIronChainMotion.Piece p = loosePiece(t, row, releaseWrist, k, parity);
      return p != null ? p.direction : null;
   }

   public static double relayLooseFinish(double t, int k, int parity) {
      int idx = 2 * k + parity;
      return smooth((t - 8.0 - Math.min(3.0, idx * 0.27)) / 5.0);
   }

   private record Chain(double side, double y0, double y1, double off, double azA, double rA, double azB, double fan, double rise) {
   }

   @FunctionalInterface
   private interface CurvePoint {
      double[] at(double var1);
   }

   private record Flight(double[] p0, double[] p1, double[] p2, double[] p3, double[] e, double tx, double tz, double[] s, double lb, double l) {
      double[] bez(double t) {
         double a = 1.0 - t;
         double[] out = new double[3];

         for (int k = 0; k < 3; k++) {
            out[k] = a * a * a * this.p0[k] + 3.0 * a * a * t * this.p1[k] + 3.0 * a * t * t * this.p2[k] + t * t * t * this.p3[k];
         }

         return out;
      }

      double[] at(double q) {
         if (q <= 0.0) {
            double[] d = RevchiIronChainMotion.unit(this.p1[0] - this.p0[0], this.p1[1] - this.p0[1], this.p1[2] - this.p0[2]);
            return new double[]{this.p0[0] + d[0] * q, this.p0[1] + d[1] * q, this.p0[2] + d[2] * q};
         } else if (q >= this.lb) {
            return new double[]{this.e[0] + this.tx * (this.l - q), this.e[1], this.e[2] + this.tz * (this.l - q)};
         } else {
            int j = 0;

            while (j < 31 && this.s[j + 1] < q) {
               j++;
            }

            double w = this.s[j + 1] - this.s[j];
            return this.bez((j + Math.max(0.0, Math.min(1.0, (q - this.s[j]) / (w == 0.0 ? 1.0 : w)))) / 32.0);
         }
      }
   }

   private record Geom(RevchiIronChainMotion.Chain c, double[] g, double phi1, double w0, double t1, double ts, double tt, double lt, double[] dirB, double[] b) {
   }

   public record Piece(double[] pos, double[] direction, double fraction) {
   }

   public record RelayRow(
      double[] origin, double[] pos, double radius, double start, double impactAt, double from, double[] endPos, double endGroundY, double tick
   ) {
      public RelayRow(double[] origin, double[] pos, double radius, double start, double impactAt) {
         this(origin, pos, radius, start, impactAt, start, null, pos[1], start);
      }
   }

   private record WarningRoute(RevchiIronChainMotion.CurvePoint at, double growth) {
   }
}
