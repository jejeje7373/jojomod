package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.skill.SkillCueState;
import org.jspecify.annotations.Nullable;

public final class YunoCrescentKamaitachiMotion implements CloverMoveMotion {
   public static final String MOVE = "yuno_crescent_kamaitachi";
   public static final int SLASHES = 5;
   public static final int EVERY = 4;
   public static final int RETURN_KNIFE = 5;
   private static final int[] LAUNCH = new int[]{0, 4, 8, 12, 12};
   private static final String[] HAND = new String[]{"hand", "hand", "offhand", "hand", "hand"};
   private static final double[] ROLL = new double[]{-12.0, 26.0, -36.0, 50.0, -50.0};
   public static final int FORM = 2;
   public static final int FLY = 7;
   public static final int BREAK = 4;
   public static final double RANGE = 14.0;
   public static final double GRAZE = 0.9;
   public static final int AIM_UNTIL = LAUNCH[4];
   private static final double ARC_R = 2.15;
   private static final double ARC_A = 0.9075712110370514;
   private static final double SY = 0.64;
   private static final double SZ = 0.768;
   private static final double HALF = 2.15 * Math.sin(0.9075712110370514);
   private static final double SAG = 2.15 * (1.0 - Math.cos(0.9075712110370514));
   private static final double DROP = 0.64 * SAG;
   private static final double BACK = 0.768 * SAG;
   private static final double SPLIT_LIFE = 4.0;
   private static final double SCAR_LIFE = 16.0;
   private static final double SCAR_STEPS = 5.0;
   private static final double SCAR_STEP = 0.012;
   public static final double AHEAD = 0.55;
   private static final double FORM_BACK = 0.3;
   private static final double GAP = 0.2;
   private static final double CREEP = 0.004;
   private static final double GROUND = 0.03;
   private static final double RAKE = 0.15;
   private static final double TARGET_R = 0.32;
   private static final double TARGET_H = 1.9;
   private static final double SCOUR_LEN = 2.0;
   private static final double SCOUR_STEPS = 5.0;
   private static final double SCOUR_LIFE = 9.0;

   public static int launchOf(int n) {
      return LAUNCH[n];
   }

   public static String handOf(int n) {
      return HAND[n];
   }

   private static double[] along(double[] p, double[] d, double s) {
      return new double[]{p[0] + d[0] * s, p[1] + d[1] * s, p[2] + d[2] * s};
   }

   private static double[] acrossOf(double[] d) {
      double l = CloverMoveCore.hypot(d[0], d[2]);
      return l > 1.0E-6 ? new double[]{-d[2] / l, 0.0, d[0] / l} : new double[]{1.0, 0.0, 0.0};
   }

   private static double[] cross(double[] a, double[] b) {
      return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
   }

   private static YunoCrescentKamaitachiMotion.Aim aimAt(CloverMoveMotion.Context c, double tick) {
      return new YunoCrescentKamaitachiMotion.Aim(c.env().aimYaw(tick), c.env().aimPoint(tick));
   }

   private static double meets(double[] p, double[] d, CloverMoveMotion.Context c, double tick) {
      double[] t = c.anchor("target", tick);
      double y0 = c.anchor("target_feet", tick)[1];
      double px = p[0] - t[0];
      double pz = p[2] - t[2];
      double a = d[0] * d[0] + d[2] * d[2];
      double h = px * d[0] + pz * d[2];
      if (a < 1.0E-9) {
         return Double.POSITIVE_INFINITY;
      } else {
         double near = -h / a;
         double d2 = px * px + pz * pz - h * h / a;
         double disc = h * h - a * (px * px + pz * pz - 0.1024);
         double s = disc >= 0.0 ? (-h - Math.sqrt(disc)) / a : near;
         double y = p[1] + d[1] * s;
         return near > 0.0 && s > 0.0 && d2 <= 0.81 && y > y0 - 0.3 && y < y0 + 1.9 + 0.3 ? s : Double.POSITIVE_INFINITY;
      }
   }

   public static double[] origin(double[] hand, double yaw) {
      return new double[]{hand[0] - Math.sin(yaw) * 0.55, hand[1], hand[2] - Math.cos(yaw) * 0.55};
   }

   public static YunoCrescentKamaitachiMotion.Slash slashOf(int n, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash[] cache = c.env().crescentCache();
      if (cache != null && cache[n] != null) {
         return cache[n];
      } else {
         YunoCrescentKamaitachiMotion.Slash k = resolve(n, c);
         if (cache != null) {
            cache[n] = k;
         }

         return k;
      }
   }

   private static YunoCrescentKamaitachiMotion.Slash resolve(int n, CloverMoveMotion.Context c) {
      double launch = c.beat("travel") + LAUNCH[n];
      double hit = launch + 7.0;
      YunoCrescentKamaitachiMotion.Aim aim = aimAt(c, launch);
      double yaw = aim.yaw();
      YunoCrescentKamaitachiMotion.Shot shot = c.env().crescentShot(n);
      double[] p;
      double[] d;
      double reach;
      double clearReach;
      double ground;
      boolean struck;
      boolean grounded;
      if (shot != null) {
         p = shot.origin();
         d = shot.direction();
         reach = shot.reach();
         clearReach = shot.clearReach();
         struck = shot.struck();
         grounded = shot.grounded();
         ground = shot.ground();
      } else {
         p = origin(c.anchor(HAND[n], launch), yaw);
         double[] v = new double[]{aim.point()[0] - p[0], aim.point()[1] - p[1], aim.point()[2] - p[2]};
         double far = CloverMoveCore.hypot(v[0], v[1], v[2]);
         if (far == 0.0 || Double.isNaN(far)) {
            far = 1.0;
         }

         d = new double[]{v[0] / far, v[1] / far, v[2] / far};
         ground = Math.min(0.0, c.anchor("target_feet", hit)[1]);
         double floor = d[1] < -1.0E-6 ? Math.max(0.0, p[1] - ground - 0.2) / -d[1] : Double.POSITIVE_INFINITY;
         double maxRange = YunoSkillRules.crescentRange(YunoSkillRules.Resolved.of(c.skills()), true, Math.min(n, 3));
         double aimed = Math.min(far, maxRange);
         double met = meets(p, d, c, hit);
         clearReach = Math.min(Math.min(aimed + 1.0, maxRange), floor);
         struck = met <= clearReach;
         reach = struck ? met : Math.min(aimed, floor);
         grounded = !struck && floor <= aimed;
      }

      double[] right = acrossOf(d);
      double[] up = cross(right, d);
      double r = ROLL[n] * Math.PI / 180.0;
      double cr = Math.cos(r);
      double sr = Math.sin(r);
      double[] cc = new double[]{right[0] * cr + up[0] * sr, up[1] * sr, right[2] * cr + up[2] * sr};
      double[] u = new double[]{up[0] * cr - right[0] * sr, up[1] * cr, up[2] * cr - right[2] * sr};
      double side = cc[1] > 0.0 ? -1.0 : 1.0;
      double[] tip = new double[3];

      for (int i = 0; i < 3; i++) {
         tip[i] = side * HALF * cc[i] - DROP * u[i] - BACK * d[i];
      }

      double[] t = along(p, d, reach);
      double low = Math.min(p[1], t[1]) + tip[1] - ground;
      double rake = low < 0.15 ? Math.min(1.0, (Math.min(p[1], t[1]) - ground) / Math.max(1.0E-6, -tip[1])) : Double.NaN;
      return new YunoCrescentKamaitachiMotion.Slash(
         n, launch, hit, p, d, reach, clearReach, t, reach / 7.0, struck, grounded, cc, u, tip, ground, rake, yaw, shot != null
      );
   }

   private static double flown(YunoCrescentKamaitachiMotion.Slash k, double tau) {
      double e = Math.max(0.0, tau - 7.0);
      double maxR = Math.max(14.0, k.clearReach());
      double on = k.ended() ? 0.004 * e : Math.min(k.speed() * (e - e * e / 8.0), Math.max(0.004 * e, maxR - k.reach()));
      return k.reach() * Math.min(1.0, tau / 7.0) + on;
   }

   private static int param(CloverMoveMotion.Context c, String key) {
      return (int)c.params().num(key, 0.0);
   }

   @Nullable
   private static YunoCrescentKamaitachiMotion.FoldEnv foldEnv(CloverMoveMotion.Context c) {
      return c.env() instanceof YunoCrescentKamaitachiMotion.FoldEnv fold ? fold : null;
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      if (YunoTreeMotion.isCuePath(fn)) {
         return YunoTreeMotion.evalCuePath(fn, t, c);
      } else if (fn.length() == 4 && fn.startsWith("fly")) {
         return fly(fn.charAt(3) - '0', t, c);
      } else if (fn.length() == 5 && fn.startsWith("dust")) {
         return dust(fn.charAt(4) - '0', t, c);
      } else {
         return switch (fn) {
            case "crescent" -> crescent(t, c);
            case "crescentDir" -> crescentDir(t, c);
            case "yw_fold_base_flight" -> foldBaseFlight(t, c);
            case "yw_fold_base_impact" -> foldBaseImpact(t, c);
            case "yw_fold_flight" -> foldFlight(t, c);
            case "yw_fold_heading" -> foldHeading(c);
            case "yw_fold_contact" -> foldContact(c);
            case "yw_fold_strike_origin" -> foldStrikeOrigin(t, c);
            case "yw_tell_lane" -> tellLane(t, c);
            case "yw_tell_heading" -> tellHeading(t, c);
            case "scour" -> scour(t, c);
            case "scourDir" -> scourDir(t, c);
            case "split" -> split(t, c);
            case "chip0" -> chip(0, false, t, c);
            case "chip1" -> chip(1, false, t, c);
            case "chip2" -> chip(2, false, t, c);
            case "chip3" -> chip(0, true, t, c);
            case "chip4" -> chip(1, true, t, c);
            case "chip5" -> chip(2, true, t, c);
            case "kick0" -> kick(false, t, c);
            case "kick1" -> kick(true, t, c);
            case "scar" -> scar(t, c);
            case "scarDir" -> scarDir(t, c);
            case "clip0" -> clip(false, t, c);
            case "clip1" -> clip(true, t, c);
            case "pairHit" -> pairHit(c);
            case "yw_return_crescent" -> returnCrescent(t, c);
            case "yw_return_dir" -> returnDir(c);
            case "yw_return_split" -> returnSplit(t, c);
            default -> throw new IllegalArgumentException("unknown Crescent Kamaitachi path " + fn);
         };
      }
   }

   @Override
   public CloverMoveMotion.Span span(String fn, double t, CloverMoveMotion.Context c) {
      if ("yw_tell_span".equals(fn)) {
         YunoTreeMotion.GroundLine line = groundLine(c);
         if (line == null) {
            return new CloverMoveMotion.Span(new double[3], new double[3], 0.0);
         } else {
            double sheetLength = c.params().num("sheetLength", 16.5);
            boolean tip = YunoTreeMotion.boolParam(c, "tip");
            YunoTreeMotion.TellSpan ts = YunoTreeMotion.crescentTellSpan(line, sheetLength, tip);
            return new CloverMoveMotion.Span(ts.tail(), ts.tip(), ts.revealed());
         }
      } else {
         throw new IllegalArgumentException("unknown Crescent Kamaitachi span " + fn);
      }
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context c) {
      return switch (fn) {
         case "yw_tell_projection" -> {
            YunoTreeMotion.GroundLine line = groundLine(c);
            yield line == null ? 0.0 : line.length() / c.params().num("sheetLength", 16.5);
         }
         case "yw_fold_strike_scale" -> YunoTreeMotion.foldStrikeScale(c.isRecipientEyes());
         default -> YunoTreeMotion.evalCueScale(fn, t, c);
      };
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context c) {
      return YunoTreeMotion.evalCueLook(fn, t, c);
   }

   @Nullable
   private static YunoTreeMotion.GroundLine groundLine(CloverMoveMotion.Context c) {
      int packet = param(c, "packet");
      boolean extended = YunoTreeMotion.boolParam(c, "extended");
      boolean tip = YunoTreeMotion.boolParam(c, "tip");
      double clearance = c.params().num("groundClearance", 0.028);
      YunoCrescentKamaitachiMotion.Slash shot = slashOf(packet, c);
      double[] from = shot.p();
      double[] end = along(shot.p(), shot.d(), shot.clearReach());
      return YunoTreeMotion.crescentTellLine(from, end, packet, extended, tip, shot.ground(), clearance);
   }

   @Nullable
   private static double[] tellLane(double t, CloverMoveMotion.Context c) {
      YunoTreeMotion.GroundLine line = groundLine(c);
      return line == null ? null : line.from();
   }

   @Nullable
   private static double[] tellHeading(double t, CloverMoveMotion.Context c) {
      YunoTreeMotion.GroundLine line = groundLine(c);
      return line == null ? null : line.delta();
   }

   @Nullable
   private static double[] foldBaseFlight(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.FoldEnv fold = foldEnv(c);
      double tick = c.start() + t;
      return fold != null && fold.foldGathering() != null && tick >= 29.0 && tick < 33.0 ? null : crescent(t, c);
   }

   @Nullable
   private static double[] foldBaseImpact(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.FoldEnv fold = foldEnv(c);
      return fold != null && fold.foldCommitted() ? null : split(t, c);
   }

   @Nullable
   private static double[] foldFlight(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.FoldEnv fold = foldEnv(c);
      if (fold != null && fold.foldGathering() != null) {
         YunoCrescentKamaitachiMotion.FoldGathering g = fold.foldGathering();
         String want = c.params().str("outcome", "");
         return !want.equals(g.outcome()) ? null : YunoTreeMotion.foldFlight(c.start() + t, g.launch(), g.impact(), g.from(), g.to());
      } else {
         return null;
      }
   }

   @Nullable
   private static double[] foldHeading(CloverMoveMotion.Context c) {
      SkillCueState cue = c.kitInstance();
      if (cue != null) {
         return new double[]{cue.number("dx", 0.0), cue.number("dy", 0.0), cue.number("dz", -1.0)};
      } else {
         YunoCrescentKamaitachiMotion.FoldEnv fold = foldEnv(c);
         return fold != null && fold.foldGathering() != null ? (double[])fold.foldGathering().dir().clone() : null;
      }
   }

   @Nullable
   private static double[] foldContact(CloverMoveMotion.Context c) {
      SkillCueState cue = c.kitInstance();
      return cue == null ? null : new double[]{cue.pos().x, cue.pos().y, cue.pos().z};
   }

   @Nullable
   private static double[] foldStrikeOrigin(double t, CloverMoveMotion.Context c) {
      SkillCueState cue = c.kitInstance();
      if (cue == null) {
         return null;
      } else {
         double[] contact = new double[]{cue.pos().x, cue.pos().y, cue.pos().z};
         double[] targetFeet = c.anchor("target_feet", c.start() + t);
         double feetY = cue.number("feet_y", targetFeet[1]);
         double[] pinnedFeet = new double[]{targetFeet[0], feetY, targetFeet[2]};
         double[] dir = new double[]{cue.number("dx", 0.0), cue.number("dy", 0.0), cue.number("dz", -1.0)};
         return YunoTreeMotion.foldStrikeOrigin(contact, c.isRecipientEyes(), pinnedFeet, dir);
      }
   }

   private static double[][] forming(YunoCrescentKamaitachiMotion.Slash k, double tau, CloverMoveMotion.Context c) {
      double tick = k.launch() + tau;
      YunoCrescentKamaitachiMotion.Aim a = aimAt(c, tick);
      double[] atLaunch = c.env().casterAt(k.launch());
      double[] now = c.env().casterAt(tick);
      double x = k.p()[0] - atLaunch[0];
      double z = k.p()[2] - atLaunch[2];
      double yaw = a.yaw() - k.yaw();
      double cs = Math.cos(yaw);
      double sn = Math.sin(yaw);
      double[] p = new double[]{now[0] + x * cs + z * sn, now[1] + k.p()[1] - atLaunch[1], now[2] - x * sn + z * cs};
      double[] d = new double[]{a.point()[0] - p[0], a.point()[1] - p[1], a.point()[2] - p[2]};
      double l = CloverMoveCore.hypot(d[0], d[1], d[2]);
      if (l == 0.0 || Double.isNaN(l)) {
         l = 1.0;
      }

      return new double[][]{p, {d[0] / l, d[1] / l, d[2] / l}};
   }

   private static double[] crescent(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = slashOf(param(c, "n"), c);
      double tau = c.start() + t - k.launch();
      if (tau < -2.000001 || tau >= 7 + (k.struck() ? 0 : 4) - 0.2) {
         return null;
      } else if (tau >= 0.0) {
         return along(k.p(), k.d(), flown(k, tau));
      } else {
         double w = -tau / 2.0;
         double[][] f = forming(k, tau, c);
         return along(f[0], f[1], -(0.3 * w * w + 0.05 * w));
      }
   }

   private static double[] crescentDir(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = slashOf(param(c, "n"), c);
      double tau = c.start() + t - k.launch();
      return tau < 0.0 ? forming(k, tau, c)[1] : k.d();
   }

   private static double[] fly(int n, double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = slashOf(n, c);
      double tau = c.start() + t - k.launch();
      return !(tau < 0.5) && !(tau >= 7.0)
         ? along(
            along(k.p(), k.d(), flown(k, tau) - 0.5 * BACK), k.c(), HALF * (2.0 * CloverMoveCore.hash01(n, (int)Math.floor(c.start() + t), 71) - 1.0) * 0.9
         )
         : null;
   }

   private static double[] rakeAt(YunoCrescentKamaitachiMotion.Slash k, double tau) {
      if (k.rakes() && !(tau < 1.0) && !(tau >= 7 + (k.ended() ? 0 : 2))) {
         double[] p = along(along(k.p(), k.d(), flown(k, tau)), k.tip(), k.rake());
         return new double[]{p[0], k.ground() + 0.03, p[2]};
      } else {
         return null;
      }
   }

   private static YunoCrescentKamaitachiMotion.Scour scourOf(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = slashOf(param(c, "n"), c);
      double level = CloverMoveCore.hypot(k.d()[0], k.d()[2]);
      if (k.rakes() && !(level < 0.2)) {
         double length = 2.0 / level;
         double end = 7 + (k.ended() ? 0 : 2);
         double s0 = flown(k, 1.0);
         double s1 = flown(k, end);
         int piece = param(c, "k");
         if (piece * length >= s1 - s0) {
            return null;
         } else {
            double far = Math.min(s0 + (piece + 1) * length, s1);
            double age = c.start() + t - k.launch() - Math.min(end, 7.0 * far / k.reach());
            return far >= length && age >= 0.0 && age < 8.8 ? new YunoCrescentKamaitachiMotion.Scour(k, far, age) : null;
         }
      } else {
         return null;
      }
   }

   private static double[] scour(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Scour o = scourOf(t, c);
      if (o == null) {
         return null;
      } else {
         YunoCrescentKamaitachiMotion.Slash k = o.k();
         double[] p = along(along(k.p(), k.d(), o.far()), k.tip(), k.rake());
         return new double[]{p[0], k.ground() + 0.006 - 0.003 - 0.012 * Math.max(0.0, Math.floor(o.age() + 1.0E-6) - 4.0), p[2]};
      }
   }

   private static double[] scourDir(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Scour o = scourOf(t, c);
      return o == null ? null : new double[]{o.k().d()[0], 0.0, o.k().d()[2]};
   }

   private static double[] dust(int n, double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = slashOf(n, c);
      return rakeAt(k, c.start() + t - k.launch());
   }

   private static YunoCrescentKamaitachiMotion.Hit hitOf(double t, CloverMoveMotion.Context c, double life) {
      double rel = c.start() + t - c.beat("impact");
      double m = Math.floor(rel / 4.0 + 1.0E-9);
      double tau = rel - m * 4.0;
      boolean b = param(c, "b") != 0;
      if (!(rel < 0.0) && !(m > 3.0) && (!b || m == 3.0) && !(tau >= life - 0.2)) {
         YunoCrescentKamaitachiMotion.Slash k = slashOf(b ? 4 : (int)m, c);
         return k.struck() ? new YunoCrescentKamaitachiMotion.Hit(k, tau) : null;
      } else {
         return null;
      }
   }

   private static double[] split(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Hit o = hitOf(t, c, 4.0);
      if (o == null) {
         return null;
      } else {
         YunoCrescentKamaitachiMotion.Slash k = o.k();
         return along(k.t(), k.d(), 0.3 * k.speed() * (o.tau() - o.tau() * o.tau() / 8.0) + 0.004 * o.tau());
      }
   }

   @Nullable
   private static YunoCrescentKamaitachiMotion.Slash returnSlashOf(CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Shot shot = c.env().crescentShot(5);
      if (shot == null) {
         return null;
      } else {
         double launch = c.beat("travel") + LAUNCH[3] + c.params().num("delay", 10.0);
         double hit = launch + 7.0;
         double far = shot.reach() > 0.0 ? shot.reach() : 1.0;
         double[] p = shot.origin();
         double[] d = shot.direction();
         return new YunoCrescentKamaitachiMotion.Slash(
            5,
            launch,
            hit,
            p,
            d,
            far,
            shot.clearReach(),
            along(p, d, far),
            far / 7.0,
            shot.struck(),
            shot.grounded(),
            null,
            null,
            null,
            shot.ground(),
            Double.NaN,
            0.0,
            true
         );
      }
   }

   private static double[] returnCrescent(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = returnSlashOf(c);
      if (k == null) {
         return null;
      } else {
         double tau = c.start() + t - k.launch();
         if (tau < -2.000001 || tau >= 7 + (k.struck() ? 0 : 4) - 0.2) {
            return null;
         } else if (tau >= 0.0) {
            return along(k.p(), k.d(), flown(k, tau));
         } else {
            double w = -tau / 2.0;
            return along(k.p(), k.d(), -(0.3 * w * w + 0.05 * w));
         }
      }
   }

   private static double[] returnDir(CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = returnSlashOf(c);
      return k == null ? null : k.d();
   }

   private static double[] returnSplit(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = returnSlashOf(c);
      if (k != null && k.struck()) {
         double tau = c.start() + t - k.hit();
         return !(tau < 0.0) && !(tau >= 3.8) ? along(along(k.p(), k.d(), k.reach()), k.d(), 0.3 * k.speed() * (tau - tau * tau / 8.0) + 0.004 * tau) : null;
      } else {
         return null;
      }
   }

   private static YunoCrescentKamaitachiMotion.Burst burstOf(double t, CloverMoveMotion.Context c) {
      int j = (int)CloverMoveCore.jsRound(c.start() + t - c.beat("impact"));
      int ph = Math.floorMod(j, 4);
      return ph == 0 ? new YunoCrescentKamaitachiMotion.Burst(j / 4, false) : (ph == 3 ? new YunoCrescentKamaitachiMotion.Burst((j + 1) / 4, true) : null);
   }

   private static double[] thrown(double[] p, double[] v, boolean back) {
      return back ? along(p, v, -1.0) : p;
   }

   private static YunoCrescentKamaitachiMotion.Struck struckAt(double t, CloverMoveMotion.Context c, boolean second) {
      YunoCrescentKamaitachiMotion.Burst b = burstOf(t, c);
      if (b != null && b.m() >= 0 && b.m() <= 3 && (!second || b.m() == 3)) {
         YunoCrescentKamaitachiMotion.Slash k = slashOf(second ? 4 : b.m(), c);
         return k.struck() ? new YunoCrescentKamaitachiMotion.Struck(k, b.back()) : null;
      } else {
         return null;
      }
   }

   private static double[] chip(int lobe, boolean second, double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Struck o = struckAt(t, c, second);
      if (o == null) {
         return null;
      } else {
         YunoCrescentKamaitachiMotion.FoldEnv fold = foldEnv(c);
         if (o.k().n() >= 3 && fold != null && fold.foldCommitted()) {
            return null;
         } else {
            YunoCrescentKamaitachiMotion.Slash k = o.k();
            double s = lobe == 2 ? 0.0 : (lobe == 1 ? -1.0 : 1.0);
            double f = lobe == 2 ? 0.55 : 0.16;
            double[] v = new double[3];

            for (int i = 0; i < 3; i++) {
               v[i] = 0.5 * s * k.c()[i] + f * k.d()[i];
            }

            return thrown(along(k.t(), k.c(), 0.3 * s), v, o.back());
         }
      }
   }

   private static double[] kick(boolean second, double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Struck o = struckAt(t, c, second);
      if (o == null) {
         return null;
      } else {
         YunoCrescentKamaitachiMotion.Slash k = o.k();
         double[] r = acrossOf(k.d());
         double side = 0.25 * (k.n() % 2 != 0 ? 1 : -1);
         return thrown(
            new double[]{k.t()[0] + r[0] * side, k.ground() + 0.1, k.t()[2] + r[2] * side}, new double[]{0.2 * k.d()[0], 0.11, 0.2 * k.d()[2]}, o.back()
         );
      }
   }

   private static YunoCrescentKamaitachiMotion.Scar scarOf(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = slashOf(param(c, "k"), c);
      double tau = c.start() + t - k.hit();
      return k.rakes() && k.ended() && tau >= 0.0 && tau < 16.0 ? new YunoCrescentKamaitachiMotion.Scar(k, tau) : null;
   }

   private static double[] scar(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Scar o = scarOf(t, c);
      if (o == null) {
         return null;
      } else {
         YunoCrescentKamaitachiMotion.Slash k = o.k();
         double[] p = along(k.t(), k.tip(), k.rake());
         return new double[]{p[0], k.ground() + 0.006 - 0.012 * Math.max(0.0, Math.floor(o.tau() + 1.0E-6) - 11.0), p[2]};
      }
   }

   private static double[] scarDir(double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Scar o = scarOf(t, c);
      return o == null ? null : new double[]{o.k().d()[0], 0.0, o.k().d()[2]};
   }

   private static double[] clip(boolean second, double t, CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Burst b = burstOf(t, c);
      if (b != null && b.m() >= 0 && b.m() <= 3 && (!second || b.m() == 3)) {
         YunoCrescentKamaitachiMotion.Slash k = slashOf(second ? 4 : b.m(), c);
         if (k.rakes() && k.ended()) {
            double[] p = along(k.t(), k.tip(), k.rake());
            return thrown(new double[]{p[0], k.ground() + 0.08, p[2]}, new double[]{-0.08 * k.d()[0], 0.11, -0.08 * k.d()[2]}, b.back());
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static double[] pairHit(CloverMoveMotion.Context c) {
      YunoCrescentKamaitachiMotion.Slash k = slashOf(3, c);
      return k.struck() ? k.t() : null;
   }

   private record Aim(double yaw, double[] point) {
   }

   private record Burst(int m, boolean back) {
   }

   public interface FoldEnv {
      @Nullable
      YunoCrescentKamaitachiMotion.FoldGathering foldGathering();

      boolean foldCommitted();
   }

   public record FoldGathering(String outcome, int launch, int impact, double[] from, double[] to, double[] dir) {
   }

   private record Hit(YunoCrescentKamaitachiMotion.Slash k, double tau) {
   }

   private record Scar(YunoCrescentKamaitachiMotion.Slash k, double tau) {
   }

   private record Scour(YunoCrescentKamaitachiMotion.Slash k, double far, double age) {
   }

   public record Shot(double[] origin, double[] direction, double reach, boolean struck, boolean grounded, double ground, double clearReach) {
      public Shot(double[] origin, double[] direction, double reach, boolean struck, boolean grounded, double ground) {
         this(origin, direction, reach, struck, grounded, ground, reach);
      }
   }

   public record Slash(
      int n,
      double launch,
      double hit,
      double[] p,
      double[] d,
      double reach,
      double clearReach,
      double[] t,
      double speed,
      boolean struck,
      boolean grounded,
      double[] c,
      double[] u,
      double[] tip,
      double ground,
      double rake,
      double yaw,
      boolean packet
   ) {
      boolean rakes() {
         return !Double.isNaN(this.rake);
      }

      boolean ended() {
         return this.struck || this.grounded;
      }
   }

   private record Struck(YunoCrescentKamaitachiMotion.Slash k, boolean back) {
   }
}
