package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class RevchiPitlessViperMotion implements CloverMoveMotion {
   public static final int VIPERS = 4;
   public static final double STRIKE = 2.0;
   public static final double FINAL = 14.0;
   public static final double TIP_RADIUS = 0.35;
   public static final double BODY_RADIUS = 0.18;
   private static final double SEG = 0.625;
   private static final double HEAD = 0.9375;
   private static final int GROUPS = 8;
   private static final int PIECES = 12;
   private static final int SEGS = 96;
   private static final double STAND = 2.3;
   private static final double STOP = 0.42;
   private static final double THROUGH = 0.35;
   private static final double GLIDE = 9.0;
   private static final double TURN = 1.6;
   private static final double HAIRPIN = 2.0;
   private static final double REACH = 2.4;
   private static final double NEAR = 0.45;
   private static final double STRAIGHTEN = 1.0;
   private static final double FOLD = 1.5;
   private static final double FAR = 2.4;
   private static final double GAP = 1.0;
   private static final double ARC = 0.6;
   private static final double CREEP = 1.0E-6;
   private static final int PER = 12;
   private static final double LUNGE = 1.9157894736842107;
   private static final RevchiPitlessViperMotion.Knots[] KNOTS = new RevchiPitlessViperMotion.Knots[]{
      new RevchiPitlessViperMotion.Knots(
         1.0,
         0.9,
         v(1.5, 1.1, -1.6),
         v(0.75, 0.3, 0.6),
         v(0.52, 0.05, 0.15),
         v(-0.9, -0.4, -3.4),
         v(-4.28, 2.09, -2.75),
         v(-0.78, 0.38, -0.5),
         v(0.8, 0.35, 0.5),
         2.2
      ),
      new RevchiPitlessViperMotion.Knots(
         -1.0,
         0.5,
         v(-1.5, 1.0, -1.6),
         v(-0.8, 0.2, 0.6),
         v(-0.52, -0.15, 0.15),
         v(1.4, -0.35, -2.4),
         v(4.54, 0.6, 2.02),
         v(0.9, 0.12, 0.4),
         v(-0.85, 0.3, -0.45),
         2.2
      ),
      new RevchiPitlessViperMotion.Knots(
         0.35,
         2.2,
         v(0.45, 1.7, -1.3),
         v(0.6, 0.85, 0.8),
         v(0.5, 0.3, 0.2),
         v(-1.3, -0.9, -2.6),
         v(-4.14, 0.1, 2.43),
         v(-0.85, 0.02, 0.5),
         v(0.75, 0.45, -0.5),
         2.2
      ),
      new RevchiPitlessViperMotion.Knots(
         -0.4,
         -0.1,
         v(-0.45, 0.8, -2.3),
         v(-0.25, -0.3, 0.9),
         v(-0.5, -0.3, 0.25),
         v(0.6, 0.8, -2.6),
         v(1.02, 3.97, 2.08),
         v(0.22, 0.86, 0.45),
         v(-0.3, 0.35, -0.9),
         0.9
      )
   };
   private static final ThreadLocal<RevchiPitlessViperMotion.Track[]> TRACKS = ThreadLocal.withInitial(() -> new RevchiPitlessViperMotion.Track[4]);
   private static final double CHEST = 1.2;
   private static final double HOME_ARC = 0.07;
   private static final double HOME_ARC_MOST = 0.55;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "spine" -> RevchiIronChainMotion.spineTop(ctx);
         case "head" -> head(t, ctx);
         case "body" -> body(t, ctx);
         case "point" -> point(t, ctx);
         case "ledgerForearm" -> ledgerForearm(t, ctx);
         case "ledgerSleeve" -> ledgerSleeve(t, ctx);
         case "ledgerReturn" -> ledgerReturn(t, ctx);
         default -> throw new IllegalArgumentException("revchi_pitless_viper.motion.js exports no " + fn);
      };
   }

   private static double[] v(double x, double y, double z) {
      return new double[]{x, y, z};
   }

   private static double smooth(double x) {
      double t = Math.max(0.0, Math.min(1.0, x));
      return t * t * (3.0 - 2.0 * t);
   }

   private static double[] scale(double[] a, double k) {
      return v(a[0] * k, a[1] * k, a[2] * k);
   }

   private static double dot(double[] a, double[] b) {
      return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
   }

   private static double[] add(double[] a, double[] b) {
      return v(a[0] + b[0], a[1] + b[1], a[2] + b[2]);
   }

   private static double[] add(double[] a, double[] b, double k) {
      return v(a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k);
   }

   private static double length(double[] a) {
      return CloverMoveCore.hypot(a[0], a[1], a[2]);
   }

   private static double[] unit(double[] a) {
      double l = length(a);
      if (l == 0.0) {
         l = 1.0;
      }

      return v(a[0] / l, a[1] / l, a[2] / l);
   }

   private static double distance(double[] a, double[] b) {
      return CloverMoveCore.hypot(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
   }

   private static List<double[]> arc(double[] from, double[] e, double[] n, double r, double angle) {
      int m = (int)Math.ceil(angle / 0.6);
      double[] o = add(from, n, r);
      List<double[]> out = new ArrayList<>();

      for (int j = 1; j <= m; j++) {
         double f = angle * j / m;
         out.add(add(add(o, n, -r * StrictMath.cos(f)), e, r * StrictMath.sin(f)));
      }

      return out;
   }

   private static List<double[]> rounded(double[] a, double[] q, double[] z) {
      double[] i = unit(add(q, a, -1.0));
      double[] o = unit(add(z, q, -1.0));
      double angle = StrictMath.acos(Math.max(-1.0, Math.min(1.0, dot(i, o))));
      if (angle < 0.6) {
         return List.of(q);
      } else if (angle <= 2.0) {
         double r = Math.min(1.6, 0.5 * Math.min(distance(a, q), distance(q, z)) / StrictMath.tan(angle / 2.0));
         double[] from = add(q, i, -r * StrictMath.tan(angle / 2.0));
         List<double[]> out = new ArrayList<>();
         out.add(from);
         out.addAll(arc(from, i, unit(add(o, i, -dot(o, i))), r, angle));
         return out;
      } else {
         double[] back = add(a, q, -1.0);
         double[] side = add(back, o, -dot(back, o));
         double[] n = unit(side);
         double r = Math.min(1.6, 0.55 * length(side));
         double[] centre = add(add(q, n, r), o, r);
         double lo = Math.PI / 2;

         double hi;
         for (hi = lo; hi < Math.PI * 2 && off(hi, centre, n, o, r, a) > 0.0; hi += 0.1) {
            lo = hi;
         }

         for (int j = 0; j < 40; j++) {
            double mid = (lo + hi) / 2.0;
            if (off(mid, centre, n, o, r, a) > 0.0) {
               lo = mid;
            } else {
               hi = mid;
            }
         }

         int steps = (int)Math.ceil(lo / 0.6);
         List<double[]> out = new ArrayList<>();

         for (int jx = steps; jx >= 0; jx--) {
            out.add(on(lo * jx / steps, centre, n, o, r));
         }

         return out;
      }
   }

   private static double[] on(double phi, double[] centre, double[] n, double[] o, double r) {
      return add(add(centre, n, -r * StrictMath.cos(phi)), o, -r * StrictMath.sin(phi));
   }

   private static double off(double phi, double[] centre, double[] n, double[] o, double r, double[] a) {
      double[] p = on(phi, centre, n, o, r);
      return dot(add(p, a, -1.0), add(p, centre, -1.0));
   }

   private static RevchiPitlessViperMotion.Tail tailKnots(RevchiPitlessViperMotion.Knots k, double[] c, double[] from) {
      double[] back = unit(k.back);
      double[] e = scale(back, -1.0);
      double[] out = unit(k.out);
      double[] n = unit(add(out, e, -dot(out, e)));
      double[] h = add(c, e, 0.35);
      List<double[]> turn = arc(h, e, n, k.r, StrictMath.acos(dot(e, out)));
      double[] last = turn.get(turn.size() - 1);
      double[] past = add(c, k.past);
      double[] loop = add(c, k.loop);
      double[] far = add(c, back, 2.4);
      double[] stop = add(c, back, 0.42);
      double[] rake = add(c, k.rake);
      List<double[]> bend = null;
      List<double[]> lobe = List.of(loop);

      for (int j = 0; j < 6; j++) {
         bend = rounded(rake, past, lobe.get(0));
         lobe = rounded(bend.get(bend.size() - 1), loop, far);
      }

      List<double[]> q = new ArrayList<>();
      q.add(rake);
      q.addAll(bend);
      q.addAll(lobe);
      q.addAll(rounded(loop, far, stop));
      q.add(stop);
      List<double[]> p = new ArrayList<>();
      p.add(from);
      p.add(rake);

      for (int j = 1; j < q.size(); j++) {
         double[] a = q.get(j - 1);
         double[] d = add(q.get(j), a, -1.0);
         int m = (int)Math.ceil(length(d) / 1.0 - 1.0E-9);

         for (int i = 1; i <= m; i++) {
            p.add(i < m ? add(a, d, (double)i / m) : q.get(j));
         }
      }

      int cut = p.size() - 1;
      p.add(h);
      p.addAll(turn);
      p.add(add(last, out, 2.0));
      p.add(add(last, out, 11.0));
      return new RevchiPitlessViperMotion.Tail(p, cut);
   }

   private static RevchiPitlessViperMotion.Track track(CloverMoveMotion.Context ctx, int v) {
      RevchiPitlessViperMotion.Knots k = KNOTS[v];
      double[] c = ctx.anchor("target", ctx.beat("impact"));
      double[] b0 = RevchiIronChainMotion.spineTop(ctx);
      double[] key = new double[]{c[0], c[1], c[2], b0[0], b0[1], b0[2]};
      RevchiPitlessViperMotion.Track[] tracks = TRACKS.get();
      if (tracks[v] != null && Arrays.equals(tracks[v].key, key)) {
         return tracks[v];
      } else {
         double[] reach = add(add(b0, k.fan), c, -1.0);
         double near = Math.min(1.0, 0.45 * length(reach) / 2.4);
         double[] b1 = add(b0, k.fan, 1.0 - 1.5 * (1.0 - near));
         double[] stood = add(b1, c, -1.0);
         RevchiPitlessViperMotion.Tail tail = tailKnots(k, c, add(c, unit(add(scale(unit(k.from), near), unit(stood), 1.0 * (1.0 - near))), 2.4 * near));
         double[] from = tail.p.get(0);
         double bulge = Math.min(0.3 * distance(b1, from), 2.6);
         double[] mid = new double[]{
            (b1[0] + from[0]) / 2.0 + k.side * bulge, Math.max(0.5, (b1[1] + from[1]) / 2.0 + k.up * bulge / 2.6), (b1[2] + from[2]) / 2.0
         };
         List<double[]> p = new ArrayList<>(List.of(b0, b1, mid));
         p.addAll(tail.p);
         RevchiPitlessViperMotion.Curve curve = new RevchiPitlessViperMotion.Curve(p);
         RevchiPitlessViperMotion.Track r = new RevchiPitlessViperMotion.Track(
            key, b0, unit(add(b1, b0, -1.0)), curve, curve.s[48], curve.s[(3 + tail.cut) * 12]
         );
         tracks[v] = r;
         return r;
      }
   }

   private static double pointQ(double tick, CloverMoveMotion.Context ctx, int v, RevchiPitlessViperMotion.Track r) {
      double travel = ctx.beat("travel");
      double release = ctx.beat("release");
      double impact = ctx.beat("impact");
      double t = travel + v;
      double i = impact + 2.0 * v;
      double f = impact + 14.0;
      double rise = 1.5 * v;
      if (tick <= t) {
         return 2.3 * smooth((tick - release - rise) / (travel - release - rise - 1.0)) + 1.0E-6 * (tick - t);
      } else if (tick <= i) {
         double u = (tick - t) / (i - t);
         return 2.3 + (r.rakeS - 2.3) * u * (0.55 + 0.45 * u);
      } else if (tick <= f) {
         return r.rakeS + (r.l - r.rakeS) * turnW((tick - i) / (f - i));
      } else {
         double glide = Math.max(1.0, Math.min(9.0, 60.9375 - r.l));
         return r.l + glide * (1.0 - StrictMath.exp(-(tick - f) * (r.l - r.rakeS) * 1.9157894736842107 / (f - i) / glide));
      }
   }

   private static double turnW(double u) {
      return u < 0.62 ? 0.72 * (1.0 - (1.0 - u / 0.62) * (1.0 - u / 0.62) * (1.0 - u / 0.62)) : 0.72 + 0.28 * StrictMath.pow((u - 0.62) / 0.38, 2.6);
   }

   private static double[] chord(RevchiPitlessViperMotion.Track r, double a, double z) {
      double[] p = r.pointAt(a);
      double[] q = r.pointAt(z);
      return add(p, add(q, p, -1.0), 0.5);
   }

   private static double rearQ(double tick, CloverMoveMotion.Context ctx, int v, RevchiPitlessViperMotion.Track r) {
      double q = pointQ(tick, ctx, v, r) - 0.9375;
      return q < 0.0 ? 0.05 * q : q;
   }

   private static int viper(CloverMoveMotion.Context ctx) {
      return (int)ctx.params().num("v", 0.0);
   }

   static RevchiEncounterChains.Strand encounterStrand(CloverMoveMotion.Context ctx, int index) {
      RevchiPitlessViperMotion.Track r = track(ctx, index);
      return new RevchiEncounterChains.Strand(r::pointAt, age -> pointQ(age, ctx, index, r), r.l, new RevchiEncounterChains.Pieces(0.9375, 0.625, 96, 0.5, 0));
   }

   static double[] head(double t, CloverMoveMotion.Context ctx) {
      RevchiPitlessViperMotion.Track r = track(ctx, viper(ctx));
      double q = rearQ(ctx.start() + t, ctx, viper(ctx), r);
      return chord(r, q, q + 0.9375);
   }

   static double[] body(double t, CloverMoveMotion.Context ctx) {
      RevchiPitlessViperMotion.Track r = track(ctx, viper(ctx));
      double q = rearQ(ctx.start() + t, ctx, viper(ctx), r) - (ctx.params().num("g", 0.0) * 12.0 + ctx.params().num("k", 0.0) + 1.0) * 0.625;
      return q < -0.3125 ? null : chord(r, q, q + 0.625);
   }

   static double[] point(double t, CloverMoveMotion.Context ctx) {
      RevchiPitlessViperMotion.Track r = track(ctx, viper(ctx));
      return r.pointAt(pointQ(ctx.start() + t, ctx, viper(ctx), r));
   }

   private static double[] ledgerForearm(double age, CloverMoveMotion.Context ctx) {
      double t = ctx.start() + age;
      double[] wrist = ctx.anchor("target", t);
      CloverMoveCore.Frame palm = ctx.recipientFrame("palm_r", t);
      return ledgerForearm(wrist, palm == null ? null : palm.at());
   }

   private static double[] ledgerSleeve(double age, CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame hand = ctx.frame("hand", ctx.start() + age);
      return ledgerSleeve(hand.at(), hand.up(), ctx.params().num("along", 0.0));
   }

   private static double[] ledgerReturn(double age, CloverMoveMotion.Context ctx) {
      double t = ctx.start() + age;
      SkillCueState cue = ctx.kitInstance();
      double[] sourceFeet = null;
      double[] casterStart = null;
      String kind = "";
      if (cue != null) {
         kind = cue.kind();
         double sx = cue.number("sourceX", Double.NaN);
         if (!Double.isNaN(sx)) {
            sourceFeet = new double[]{sx, cue.number("sourceY", 0.0), cue.number("sourceZ", 0.0)};
         }

         casterStart = new double[]{cue.pos().x, cue.pos().y, cue.pos().z};
      }

      double[] targetAnchor = ctx.anchor("target", t);
      CloverMoveCore.Frame palm = ctx.recipientFrame("palm_r", t);
      double[] to = palm != null ? palm.at() : ctx.anchor("hand", t);
      return ledgerReturn(age, ctx.start(), ctx.end(), sourceFeet, targetAnchor, to, casterStart, kind);
   }

   public static double[] ledgerForearm(double[] wrist, double[] casterPalm) {
      if (casterPalm == null) {
         return new double[]{0.0, -1.0, 0.0};
      } else {
         double[] along = new double[]{casterPalm[0] - wrist[0], casterPalm[1] - wrist[1], casterPalm[2] - wrist[2]};
         return length(along) > 1.0E-4 ? along : new double[]{0.0, -1.0, 0.0};
      }
   }

   public static double[] ledgerSleeve(double[] handAt, double[] handUp, double along) {
      return new double[]{handAt[0] + handUp[0] * along, handAt[1] + handUp[1] * along, handAt[2] + handUp[2] * along};
   }

   public static double[] ledgerReturn(
      double age, double start, double end, double[] sourceFeetOrNull, double[] targetAnchor, double[] toPalmOrHand, double[] casterStartPosOrNull, String kind
   ) {
      double[] from = sourceFeetOrNull != null ? new double[]{sourceFeetOrNull[0], sourceFeetOrNull[1] + 1.2, sourceFeetOrNull[2]} : targetAnchor;
      double span = end - start;
      double u = smooth(span != 0.0 ? age / span : 0.0);
      double arc = StrictMath.sin(Math.PI * u);
      double rise = Math.min(0.55, 0.07 * distance(from, toPalmOrHand));
      double[] path = new double[]{
         from[0] + (toPalmOrHand[0] - from[0]) * u, from[1] + (toPalmOrHand[1] - from[1]) * u + rise * arc, from[2] + (toPalmOrHand[2] - from[2]) * u
      };
      if (casterStartPosOrNull != null) {
         double dx = casterStartPosOrNull[0] - from[0];
         double dz = casterStartPosOrNull[2] - from[2];
         double gap = Math.hypot(dx, dz);
         boolean wide = "spare_loop_refund".equals(kind) || "careful_measure_refund".equals(kind);
         double bow = wide ? arc : arc * (1.0 - smooth((gap - 2.0) / 1.5));
         double sweep = wide ? Math.min(3.2, 0.55 + gap * 0.38) : 1.3;
         path[0] += sweep * bow * (gap > 0.001 ? dz / gap : 1.0);
         path[1] += (wide ? -0.62 : 0.45) * bow;
         path[2] -= sweep * bow * (gap > 0.001 ? dx / gap : 0.0);
      }

      return path;
   }

   private static final class Curve {
      private final double[][] p;
      private final double[] gap;
      final double[] s;

      Curve(List<double[]> knots) {
         int n = knots.size();
         this.p = new double[n + 2][];

         for (int j = 0; j < n; j++) {
            this.p[j + 1] = knots.get(j);
         }

         this.p[0] = RevchiPitlessViperMotion.add(this.p[1], RevchiPitlessViperMotion.add(this.p[1], this.p[2], -1.0));
         this.p[n + 1] = RevchiPitlessViperMotion.add(this.p[n], RevchiPitlessViperMotion.add(this.p[n], this.p[n - 1], -1.0));
         this.gap = new double[n + 1];

         for (int j = 0; j <= n; j++) {
            this.gap[j] = Math.sqrt(RevchiPitlessViperMotion.distance(this.p[j], this.p[j + 1]));
         }

         this.s = new double[(n - 1) * 12 + 1];
         double[] a = knots.get(0);

         for (int j = 1; j < this.s.length; j++) {
            double[] q = this.at(j / 12.0);
            this.s[j] = this.s[j - 1] + RevchiPitlessViperMotion.distance(a, q);
            a = q;
         }
      }

      double[] at(double f) {
         int j = (int)Math.max(0.0, Math.min((double)(this.p.length - 4), Math.floor(f)));
         double[] a = this.p[j];
         double[] b = this.p[j + 1];
         double[] c = this.p[j + 2];
         double[] d = this.p[j + 3];
         double[] out = new double[3];
         double t1 = this.gap[j];
         double t2 = t1 + this.gap[j + 1];
         double t3 = t2 + this.gap[j + 2];
         double t = t1 + (f - j) * (t2 - t1);

         for (int i = 0; i < 3; i++) {
            double a1 = mix(a[i], b[i], 0.0, t1, t);
            double a2 = mix(b[i], c[i], t1, t2, t);
            double a3 = mix(c[i], d[i], t2, t3, t);
            out[i] = mix(mix(a1, a2, 0.0, t2, t), mix(a2, a3, t1, t3, t), t1, t2, t);
         }

         return out;
      }

      private static double mix(double a, double b, double ta, double tb, double t) {
         return a * ((tb - t) / (tb - ta)) + b * ((t - ta) / (tb - ta));
      }
   }

   private record Knots(double side, double up, double[] fan, double[] from, double[] rake, double[] past, double[] loop, double[] back, double[] out, double r) {
   }

   private record Tail(List<double[]> p, int cut) {
   }

   private record Track(double[] key, double[] b0, double[] lean, RevchiPitlessViperMotion.Curve curve, double rakeS, double l) {
      double[] pointAt(double q) {
         if (q <= 0.0) {
            return RevchiPitlessViperMotion.add(this.b0, this.lean, q);
         } else {
            double[] s = this.curve.s;
            int lo = 0;
            int hi = s.length - 2;

            while (lo < hi) {
               int mid = lo + hi >>> 1;
               if (s[mid + 1] < q) {
                  lo = mid + 1;
               } else {
                  hi = mid;
               }
            }

            double w = s[lo + 1] - s[lo];
            return this.curve.at((lo + Math.max(0.0, Math.min(1.0, (q - s[lo]) / (w == 0.0 ? 1.0 : w)))) / 12.0);
         }
      }
   }
}
