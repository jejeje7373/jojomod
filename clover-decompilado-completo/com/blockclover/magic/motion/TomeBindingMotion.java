package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class TomeBindingMotion implements CloverMoveMotion {
   public static final double CHAIN_H = 1.0;
   public static final double PITCH = 0.8;
   public static final double SPEED = 1.5;
   public static final int MIN_FLIGHT = 4;
   public static final int DRAG_TICKS = 12;
   public static final double DRAG_TO = 1.5;
   public static final int MISS_SHOW = 8;
   public static final int FLIGHT = 4;
   public static final int PIECES = 15;
   public static final int PREVIEW_CHAINS = 3;
   public static final double PREVIEW_OUT = 4.0;
   public static final double COLLAR = 0.5;
   public static final double HOOP = 0.72;
   public static final double CRUMBLE = 10.0;
   private static final double GROUND = 0.14;
   private static final double TAU = Math.PI * 2;
   private static final int SAMPLES = 16;
   private static final int SPIKE_FLY = 0;
   private static final int SPIKE_HOLD = 2;
   private static final int SPIKE_BIND = 6;
   private static final int SPIKE_FALL = 10;
   private static final int SPIKE_LOOP = 4;
   private static final int SPIKE_FALLS = 5;
   private static final int SEAL_SLAM = 0;
   private static final int SEAL_HOLD = 3;
   private static final int SEAL_BIND = 7;
   private static final int SEAL_FADE = 11;
   private static final int SEAL_SLAMS = 3;
   private static final int SEAL_LOOP = 4;
   private static final int SEAL_FADES = 5;
   private static final int LINK_FLY = 0;
   private static final int LINK_TAUT = 1;
   private static final int LINK_FLASH = 5;
   private static final int LINK_FALL = 6;
   private static final int LINK_LOOP = 4;
   private static final int LINK_FALLS = 5;
   private static final int CLAW_OPEN = 0;
   private static final int CLAW_SHUT = 1;
   private static final int CLAW_FALL = 2;
   private static final int CLAW_FALLS = 5;
   private static final int BIND_WRAP = 0;
   private static final int BIND_HOLD = 3;
   private static final int BIND_FLASH = 7;
   private static final int BIND_FALL = 8;
   private static final int BIND_WRAPS = 3;
   private static final int BIND_LOOP = 4;
   private static final int BIND_FALLS = 5;
   private static final int SCRAPE_GROW = 0;
   private static final int SCRAPE_FADE = 8;
   private static final int SCRAPE_GROWS = 8;
   private static final int SCRAPE_FADES = 4;
   private static final double SCRAPE_LENGTH = 4.5;

   private static double clamp01(double v) {
      return Math.max(0.0, Math.min(1.0, v));
   }

   private static int whole(double t) {
      return (int)Math.floor(t + 1.0E-6);
   }

   private static double[] mix(double[] a, double[] b, double k) {
      return new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
   }

   private static double[] sub(double[] a, double[] b) {
      return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
   }

   private static double[] flatDir(double[] a, double[] b) {
      double x = b[0] - a[0];
      double z = b[2] - a[2];
      double l = Math.hypot(x, z);
      return l > 1.0E-6 ? new double[]{x / l, 0.0, z / l} : new double[]{0.0, 0.0, -1.0};
   }

   private static double dist(double[] a, double[] b) {
      return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
   }

   private static double sstep(double a, double b, double x) {
      double t = clamp01((x - a) / (b - a));
      return t * t * (3.0 - 2.0 * t);
   }

   private static double hash(int a, int b) {
      int h = a * 374761393 + b * 668265263;
      h = (h ^ h >>> 13) * 1274126177;
      return Integer.toUnsignedLong(h ^ h >>> 16) / 4.2949673E9F;
   }

   private static boolean isGone(CloverMoveMotion.Context ctx) {
      JsonElement e = ctx.params().json().get("gone");
      return e != null && e.isJsonPrimitive() && e.getAsBoolean();
   }

   private static boolean isOdd(CloverMoveMotion.Context ctx) {
      JsonElement e = ctx.params().json().get("odd");
      return e != null && e.isJsonPrimitive() && e.getAsBoolean();
   }

   @Nullable
   private static TomeBindingEnv liveEnv(CloverMoveMotion.Context ctx) {
      return ctx.env() instanceof TomeBindingEnv env && env.liveBinding() ? env : null;
   }

   private static double[] previewTarget(CloverMoveMotion.Context ctx) {
      double[] g = ctx.anchor("target_feet", ctx.beat("travel"));
      return new double[]{g[0], 0.0, g[2]};
   }

   private static double[] previewPoint(CloverMoveMotion.Context ctx) {
      double[] g = previewTarget(ctx);
      double d = Math.hypot(g[0], g[2]);
      double k = d > 1.0E-6 ? Math.max(0.15, (d - 4.0) / d) : 0.0;
      return new double[]{g[0] * k, g[1], g[2] * k};
   }

   private static double[] mouthOf(CloverMoveMotion.Context ctx) {
      double[] h = ctx.anchor("offhand", ctx.beat("travel"));
      return new double[]{h[0] - 0.04, h[1] + 0.14, h[2] - 0.2};
   }

   @Nullable
   private static TomeBindingMotion.AnchorData anchorRow(CloverMoveMotion.Context ctx) {
      TomeBindingEnv live = liveEnv(ctx);
      if (live != null) {
         TomeBindingEnv.Anchor a = live.bindingAnchor();
         return a == null
            ? null
            : new TomeBindingMotion.AnchorData(a.pos(), a.mouth() != null ? a.mouth() : mouthOf(ctx), (double)a.leaveTick(), (double)a.slamTick());
      } else {
         return new TomeBindingMotion.AnchorData(previewPoint(ctx), mouthOf(ctx), ctx.beat("travel"), ctx.beat("impact"));
      }
   }

   private static boolean anchorOver(double t, CloverMoveMotion.Context ctx) {
      if (isGone(ctx)) {
         return false;
      } else {
         TomeBindingEnv live = liveEnv(ctx);
         if (live == null) {
            return ctx.start() + t >= ctx.beat("dissipate");
         } else {
            TomeBindingEnv.Anchor a = live.bindingAnchor();
            return a != null && a.finishedAt() >= 0 && ctx.start() + t >= a.finishedAt();
         }
      }
   }

   private static TomeBindingMotion.ChainRow previewChain(int c, CloverMoveMotion.Context ctx) {
      double[] P = previewPoint(ctx);
      double[] T = previewTarget(ctx);
      double[] d = flatDir(P, T);
      double launch = ctx.beat("impact");
      double release = ctx.beat("dissipate");
      double[] end;
      if (c == 0) {
         end = T;
      } else {
         double deg = c == 1 ? 118.0 : -104.0;
         double r = c == 1 ? 4.7 : 3.3;
         double a = Math.toRadians(deg);
         double cs = Math.cos(a);
         double sn = Math.sin(a);
         end = new double[]{P[0] + (d[0] * cs + d[2] * sn) * r, P[1], P[2] + (d[2] * cs - d[0] * sn) * r};
      }

      double len = Math.hypot(end[0] - P[0], end[2] - P[2]);
      double arrive = launch + Math.max(4.0, Math.ceil(len / 1.5 - 1.0E-6));
      double[] fromUp = new double[]{P[0], P[1] + 1.0, P[2]};
      double[] toUp = new double[]{end[0], end[1] + 1.0, end[2]};
      if (c != 0) {
         return new TomeBindingMotion.ChainRow(c, fromUp, toUp, launch, arrive, false, true, null, null, null, 0.0, 0.0, false, 0.0, 0.0, arrive + 8.0, null);
      } else {
         double[] goal = len > 1.5 ? new double[]{P[0] + d[0] * 1.5, T[1], P[2] + d[2] * 1.5} : T;
         return new TomeBindingMotion.ChainRow(
            c, fromUp, toUp, launch, arrive, false, false, arrive, T, goal, arrive, arrive + 12.0, true, arrive + 12.0, release, release, null
         );
      }
   }

   @Nullable
   private static TomeBindingMotion.ChainRef chainOf(double t, CloverMoveMotion.Context ctx, int c) {
      boolean gone = isGone(ctx);
      TomeBindingEnv live = liveEnv(ctx);
      if (live != null) {
         TomeBindingEnv.Anchor a = live.bindingAnchor();
         if (a != null && c >= 0 && c < a.chains().size()) {
            TomeBindingEnv.Chain ch = a.chains().get(c);
            boolean missed = ch.phase() == 3;
            boolean caught = ch.phase() == 1 || ch.phase() == 2 || ch.phase() == 4;
            double until = missed ? ch.arriveTick() + 8 : (ch.endedAtTick() >= 0 ? ch.endedAtTick() : (ch.rootUntilTick() >= 0 ? ch.rootUntilTick() : 10000.0));
            TomeBindingMotion.ChainRow row = new TomeBindingMotion.ChainRow(
               ch.index(),
               ch.from(),
               ch.to(),
               (double)ch.launchTick(),
               (double)ch.arriveTick(),
               ch.blocked(),
               missed,
               caught ? (double)ch.arriveTick() : null,
               ch.dragFrom(),
               ch.dragTo(),
               (double)ch.dragStartTick(),
               (double)ch.dragEndTick(),
               caught,
               (double)ch.dragEndTick(),
               (double)ch.rootUntilTick(),
               until,
               ch.bodyFeet()
            );
            double T = ctx.start() + t;
            if (gone) {
               if (missed) {
                  return null;
               } else {
                  return !caught ? null : new TomeBindingMotion.ChainRef(row, Math.max(row.arrive + 1.0, until), t);
               }
            } else {
               return !(T < row.launch) && !(T >= until) ? new TomeBindingMotion.ChainRef(row, T, null) : null;
            }
         } else {
            return null;
         }
      } else {
         TomeBindingMotion.ChainRow row = previewChain(c, ctx);
         double T = ctx.start() + t;
         return (gone ? c == 0 : !(T >= row.until)) ? new TomeBindingMotion.ChainRef(row, gone ? row.until + 20.0 : T, gone ? t : null) : null;
      }
   }

   private static double[] previewBody(double T, TomeBindingMotion.ChainRow row) {
      return mix(row.dragFrom, row.dragTo, clamp01((T - row.dragStart) / 12.0));
   }

   @Nullable
   private static TomeBindingMotion.ChainGeom chain(double t, CloverMoveMotion.Context ctx, int c) {
      TomeBindingMotion.ChainRef o = chainOf(t, ctx, c);
      if (o == null) {
         return null;
      } else {
         TomeBindingMotion.ChainRow row = o.row;
         double T = o.T;
         Double fall = o.fall;
         double[] dir = flatDir(row.from, row.to);
         double[] side = new double[]{-dir[2], 0.0, dir[0]};
         double[] A = new double[]{row.from[0] + dir[0] * 0.5, row.from[1], row.from[2] + dir[2] * 0.5};
         double span = Math.hypot(row.to[0] - row.from[0], row.to[2] - row.from[2]);
         double floor = row.from[1] - 1.0 + 0.14;
         double age = T - row.arrive;
         boolean held = row.caught != null && !row.missed && age >= 0.0;
         double seed = hash(row.chain, 7) * (Math.PI * 2);
         double[] feet = null;
         double k = 1.0;
         double[][] pts = new double[17][3];
         double[] cum = new double[17];
         double[] H;
         String phase;
         if (held) {
            feet = row.liveFeet != null ? row.liveFeet : previewBody(T, row);
            double[] to = flatDir(feet, row.from);
            double reach = Math.hypot(feet[0] - row.from[0], feet[2] - row.from[2]);
            double out = Math.min(0.72, Math.max(0.0, reach - 0.5 - 0.05));
            H = new double[]{feet[0] + to[0] * out, feet[1] + 0.94, feet[2] + to[2] * out};
            boolean rooted = row.hasRestrain && T >= row.restrainStart;
            double snap = 0.3 * Math.exp(-0.7 * age) * Math.cos(2.4 * age);
            double drop = fall == null ? 0.0 : 0.022 * fall * fall;
            phase = "held";

            for (int i = 0; i <= 16; i++) {
               double u = 1.0 - i / 16.0;
               double[] base = mix(A, H, u);
               double bow = Math.sin(Math.PI * u);
               double yOff = snap * Math.sin((Math.PI * 3) * u) + (rooted ? -0.07 * bow : 0.03 * Math.sin(9.0 * u + 5.0 * T) * bow) - drop * (0.35 + bow);
               pts[i] = new double[]{base[0], Math.max(floor, base[1] + yOff), base[2]};
               if (i > 0) {
                  cum[i] = cum[i - 1] + dist(pts[i], pts[i - 1]);
               }
            }
         } else {
            k = clamp01((T - row.launch) / Math.max(1.0, row.arrive - row.launch));
            double over = row.missed && !row.blocked ? 0.9 * sstep(0.0, 1.5, age) : 0.0;
            double sink = row.missed ? Math.pow(clamp01(age / 1.5), 2.0) : 0.0;
            double bounce = row.missed && age > 1.5 ? 0.12 * Math.exp(-1.1 * (age - 1.5)) * Math.abs(Math.sin(2.6 * (age - 1.5))) : 0.0;
            H = new double[]{row.from[0] + dir[0] * (span * k + over), row.from[1] - 0.86 * sink + bounce, row.from[2] + dir[2] * (span * k + over)};
            if (span * k + over < 0.6) {
               return new TomeBindingMotion.ChainGeom(null, cum, 0.0, A, A, dir, "fly", age, k, row, T, fall, null, floor);
            }

            double lay = row.missed ? sstep(0.3, 2.6, age) : 0.0;
            double drop = fall == null ? 0.0 : clamp01(0.03 * fall * fall);
            double lift = 0.2 + 0.75 * Math.min(1.0, span / 4.0) * (1.0 - k * k);
            double swing = 0.6 * Math.min(1.0, span / 4.0) * (1.0 - k) * Math.cos((Math.PI * 11.0 / 5.0) * k + seed);
            phase = row.missed ? "miss" : "fly";
            double m = Math.max(lay, drop);
            double reach = dist(A, H);

            for (int ix = 0; ix <= 16; ix++) {
               double u = 1.0 - ix / 16.0;
               double[] base = mix(A, H, u);
               double bow = Math.sin(Math.PI * u);
               double air = base[1] + lift * bow - floor;
               double slack = 0.22 * bow * Math.sin(seed + 5.0 * u);
               double lying = (row.from[1] - floor) * Math.pow(Math.max(0.0, 1.0 - u * reach / 1.1), 2.0);
               double sx = side[0] * (swing * bow + slack * m);
               double sy = floor + air * (1.0 - m) + lying * m - base[1];
               double sz = side[2] * (swing * bow + slack * m);
               pts[ix] = new double[]{base[0] + sx, Math.max(floor, base[1] + sy), base[2] + sz};
               if (ix > 0) {
                  cum[ix] = cum[ix - 1] + dist(pts[ix], pts[ix - 1]);
               }
            }
         }

         return new TomeBindingMotion.ChainGeom(pts, cum, cum[16], H, A, dir, phase, age, k, row, T, fall, feet, floor);
      }
   }

   private static TomeBindingMotion.Along along(TomeBindingMotion.ChainGeom g, double s) {
      int i = 1;

      while (i < 16 && g.cum[i] < s) {
         i++;
      }

      double[] a = g.pts[i - 1];
      double[] b = g.pts[i];
      double l = g.cum[i] - g.cum[i - 1];
      if (l == 0.0) {
         l = 1.0;
      }

      double ck = clamp01((s - g.cum[i - 1]) / l);
      return new TomeBindingMotion.Along(mix(a, b, ck), sub(a, b));
   }

   private static int[] linkOf(CloverMoveMotion.Context ctx) {
      int k = (int)ctx.params().num("k", 0.0);
      int odd = isOdd(ctx) ? 1 : 0;
      int explicitChain = (int)ctx.params().num("chain", -1.0);
      int explicitLink = (int)ctx.params().num("link", -1.0);
      if (explicitChain >= 0 && explicitLink >= 0) {
         return new int[]{explicitChain, explicitLink};
      } else {
         TomeBindingEnv live = liveEnv(ctx);
         if (live == null) {
            return new int[]{k % 3, 2 * (k / 3) + odd};
         } else {
            TomeBindingEnv.Anchor a = live.bindingAnchor();
            int n = a != null && !a.chains().isEmpty() ? Math.min(3, a.chains().size()) : 1;
            return new int[]{k % n, 2 * (k / n) + odd};
         }
      }
   }

   private static double linkS(int j) {
      return 0.42 + 0.8 * j;
   }

   private static double crumbled(TomeBindingMotion.ChainGeom g, double s) {
      double c = g.fall != null ? g.fall / 10.0 : ("miss".equals(g.phase) ? (g.age - 2.0) / 8.0 : 0.0);
      return clamp01(c * 1.5 - 0.5 * clamp01(s / Math.max(1.0, g.L)));
   }

   @Nullable
   private static TomeBindingMotion.ChainGeom heldChain(double t, CloverMoveMotion.Context ctx) {
      int c = (int)ctx.params().num("chain", 0.0);
      TomeBindingMotion.ChainGeom g = chain(t, ctx, c);
      return g != null && "held".equals(g.phase) ? g : null;
   }

   private static double anchorAge(double t, CloverMoveMotion.Context ctx) {
      TomeBindingMotion.AnchorData a = anchorRow(ctx);
      return a != null && !anchorOver(t, ctx) ? ctx.start() + t - a.from : -1.0;
   }

   private static boolean holding(double t, CloverMoveMotion.Context ctx) {
      TomeBindingEnv live = liveEnv(ctx);
      if (live != null) {
         TomeBindingEnv.Anchor a = live.bindingAnchor();
         if (a == null) {
            return false;
         } else {
            for (TomeBindingEnv.Chain ch : a.chains()) {
               if (ch.phase() == 1 || ch.phase() == 2) {
                  return true;
               }
            }

            return false;
         }
      } else {
         TomeBindingMotion.ChainRow r = previewChain(0, ctx);
         double T = ctx.start() + t;
         return T >= r.arrive && T < r.until;
      }
   }

   @Nullable
   private static double[] spikeAt(double t, CloverMoveMotion.Context ctx) {
      TomeBindingMotion.AnchorData a = anchorRow(ctx);
      if (a == null) {
         return null;
      } else if (isGone(ctx)) {
         return t < 14.0 ? new double[]{a.pos[0], a.pos[1] - 0.006 * t * t, a.pos[2]} : null;
      } else {
         double s = anchorAge(t, ctx);
         double span = Math.max(1.0, a.slam - a.from);
         double k = s / span;
         if (s < 0.0) {
            return null;
         } else if (k >= 1.0) {
            double d = s - span;
            return new double[]{a.pos[0], a.pos[1] - 0.07 * Math.exp(-0.9 * d) * Math.cos(2.6 * d), a.pos[2]};
         } else {
            double apex = Math.max(a.mouth[1], a.pos[1]) + 2.35;
            double h = sstep(0.0, 0.72, k);
            double y = k < 0.62
               ? a.mouth[1] + (apex - a.mouth[1]) * Math.sin(k / 0.62 * Math.PI * 0.5)
               : apex + (a.pos[1] - apex) * Math.pow((k - 0.62) / 0.38, 2.0);
            return new double[]{a.mouth[0] + (a.pos[0] - a.mouth[0]) * h, y, a.mouth[2] + (a.pos[2] - a.mouth[2]) * h};
         }
      }
   }

   private static double spikeScaleAt(double t, CloverMoveMotion.Context ctx) {
      TomeBindingMotion.AnchorData a = anchorRow(ctx);
      double s = anchorAge(t, ctx);
      return a != null && !isGone(ctx) ? 0.16 + 0.84 * sstep(0.0, 0.6, s / Math.max(1.0, a.slam - a.from)) : 1.0;
   }

   @Nullable
   private static double[] chainPoint(String kind, double t, CloverMoveMotion.Context ctx, int c) {
      TomeBindingMotion.ChainGeom g = chain(t, ctx, c);
      if (g == null) {
         return null;
      } else {
         return switch (kind) {
            case "burst" -> g.fall == null && g.T - g.row.launch < 1.6 ? g.A : null;
            case "shed" -> g.pts != null
                  && g.fall == null
                  && !"miss".equals(g.phase)
                  && (!"held".equals(g.phase) || !g.row.hasRestrain || !(g.T >= g.row.restrainStart))
               ? along(g, g.L * hash(whole(g.T * 4.0), 11 + g.row.chain)).at
               : null;
            case "bite" -> "held".equals(g.phase) && g.fall == null && g.age < 1.4 ? g.H : null;
            case "stagger" -> "held".equals(g.phase) && g.fall == null && g.age < 2.0 ? new double[]{g.feet[0], g.feet[1] + 0.1, g.feet[2]} : null;
            case "heels" -> "held".equals(g.phase) && g.fall == null && g.row.dragFrom != null && g.row.dragTo != null
               ? (
                  !(g.T < g.row.dragStart + 0.5)
                        && !(g.T >= g.row.dragEnd + 1.2)
                        && !(Math.hypot(g.row.dragTo[0] - g.row.dragFrom[0], g.row.dragTo[2] - g.row.dragFrom[2]) < 0.2)
                     ? new double[]{g.feet[0] + g.dir[0] * 0.25, g.feet[1] + 0.08, g.feet[2] + g.dir[2] * 0.25}
                     : null
               )
               : null;
            case "strain" -> "held".equals(g.phase) && g.fall == null && g.age > 3.0 ? new double[]{g.feet[0], g.feet[1] + 1.05, g.feet[2]} : null;
            case "thud" -> g.pts != null && "miss".equals(g.phase) && g.age >= 1.2 && g.age < 2.8 ? new double[]{g.pts[0][0], g.floor, g.pts[0][2]} : null;
            case "crumb" -> {
               if (g.pts == null) {
                  yield null;
               } else {
                  boolean on = g.fall != null ? g.fall < 9.0 : "miss".equals(g.phase) && g.age >= 2.5 && g.age < 9.0;
                  yield on ? along(g, g.L * hash(whole(t * 4.0), 23 + g.row.chain)).at : null;
               }
            }
            case "shell" -> "held".equals(g.phase) && g.fall != null && g.fall < 7.0
               ? new double[]{g.feet[0], g.feet[1] + 0.5 + 0.9 * hash(whole(t * 4.0), 5), g.feet[2]}
               : null;
            default -> null;
         };
      }
   }

   @Nullable
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      int under = fn.lastIndexOf(95);
      if (under > 0 && under < fn.length() - 1 && Character.isDigit(fn.charAt(under + 1))) {
         String kind = fn.substring(0, under);
         int idx = Integer.parseInt(fn.substring(under + 1));
         TomeBindingEnv live = liveEnv(ctx);
         int total = live != null && live.bindingAnchor() != null ? live.bindingAnchor().chains().size() : 3;
         List<double[]> livePts = new ArrayList<>(total);

         for (int j = 0; j < total; j++) {
            double[] p = chainPoint(kind, t, ctx, j);
            if (p != null) {
               livePts.add(p);
            }
         }

         return livePts.isEmpty() ? null : livePts.get(idx % livePts.size());
      } else {
         return switch (fn) {
            case "link" -> {
               int[] cj = linkOf(ctx);
               TomeBindingMotion.ChainGeom g = chain(t, ctx, cj[0]);
               double s = linkS(cj[1]);
               yield g != null && g.pts != null && !(s > g.L - 0.12) && !(crumbled(g, s) >= 1.0) ? along(g, s).at : null;
            }
            case "linkDir" -> {
               int[] cj = linkOf(ctx);
               TomeBindingMotion.ChainGeom g = chain(t, ctx, cj[0]);
               yield g != null && g.pts != null ? along(g, linkS(cj[1])).dir : new double[]{0.0, 0.0, -1.0};
            }
            case "claw" -> {
               int c = (int)ctx.params().num("k", 0.0);
               TomeBindingMotion.ChainGeom g = chain(t, ctx, c);
               yield g != null && !"held".equals(g.phase) && (g.pts == null || !(crumbled(g, 0.0) >= 1.0))
                  ? (g.pts != null ? g.pts[0] : new double[]{g.A[0], g.A[1], g.A[2]})
                  : null;
            }
            case "clawDir" -> {
               int c = (int)ctx.params().num("k", 0.0);
               TomeBindingMotion.ChainGeom g = chain(t, ctx, c);
               if (g == null) {
                  yield new double[]{0.0, 0.0, -1.0};
               } else if (g.pts == null) {
                  yield g.dir;
               } else {
                  double[] d = sub(g.pts[0], g.pts[1]);
                  double bite = "miss".equals(g.phase) ? sstep(0.0, 1.5, g.age) : 0.0;
                  yield new double[]{
                     d[0] * (1.0 - bite) + g.dir[0] * bite * 0.6,
                     d[1] * (1.0 - bite) - 0.8 * bite * (g.age < 1.5 ? 1.0 : 0.35),
                     d[2] * (1.0 - bite) + g.dir[2] * bite * 0.6
                  };
               }
            }
            case "bind" -> {
               TomeBindingMotion.ChainGeom g = heldChain(t, ctx);
               yield g != null && (g.fall == null || !(g.fall >= 10.0))
                  ? (g.fall == null ? g.feet : new double[]{g.feet[0], g.feet[1] - 0.012 * g.fall * g.fall, g.feet[2]})
                  : null;
            }
            case "bindDir" -> {
               TomeBindingMotion.ChainGeom g = heldChain(t, ctx);
               yield g != null ? flatDir(g.feet, g.row.from) : new double[]{0.0, 0.0, -1.0};
            }
            case "scrape" -> {
               TomeBindingMotion.ChainGeom g = heldChain(t, ctx);
               if (g != null && g.row.dragFrom != null && (g.fall == null || !(g.fall >= 14.0))) {
                  double[] from = g.row.dragFrom;
                  yield Math.hypot(g.feet[0] - from[0], g.feet[2] - from[2]) < 0.5625 ? null : new double[]{from[0], from[1] + 0.02, from[2]};
               } else {
                  yield null;
               }
            }
            case "scrapeDir" -> {
               TomeBindingMotion.ChainGeom g = heldChain(t, ctx);
               yield g != null && g.row.dragFrom != null ? flatDir(g.row.dragFrom, g.row.from) : new double[]{0.0, 0.0, -1.0};
            }
            case "spike" -> spikeAt(t, ctx);
            case "seal" -> {
               TomeBindingMotion.AnchorData a = anchorRow(ctx);
               yield a == null
                  ? null
                  : (
                     isGone(ctx)
                        ? (t < 16.0 ? new double[]{a.pos[0], a.pos[1], a.pos[2]} : null)
                        : (anchorAge(t, ctx) >= a.slam - a.from ? new double[]{a.pos[0], a.pos[1], a.pos[2]} : null)
                  );
            }
            case "spikeTrail" -> {
               TomeBindingMotion.AnchorData a = anchorRow(ctx);
               double s = anchorAge(t, ctx);
               if (a != null && !isGone(ctx) && !(s < 0.3) && !(s >= a.slam - a.from)) {
                  double[] p = spikeAt(t, ctx);
                  yield p == null ? null : new double[]{p[0], p[1] + 1.2 * spikeScaleAt(t, ctx), p[2]};
               } else {
                  yield null;
               }
            }
            case "slam" -> {
               TomeBindingMotion.AnchorData a = anchorRow(ctx);
               double s = a != null && !isGone(ctx) ? anchorAge(t, ctx) - (a.slam - a.from) : -1.0;
               yield s >= 0.0 && s < 1.6 ? new double[]{a.pos[0], a.pos[1] + 0.12, a.pos[2]} : null;
            }
            case "sealMote" -> {
               TomeBindingMotion.AnchorData a = anchorRow(ctx);
               double s = a != null && !isGone(ctx) ? anchorAge(t, ctx) - (a.slam - a.from) : -1.0;
               if (s < 3.0) {
                  yield null;
               } else {
                  int n = whole(ctx.start() + t);
                  double ang = (Math.PI * 2) * (n * 0.382 % 1.0);
                  double r = n % 3 == 0 ? 1.1 : 2.45;
                  yield new double[]{a.pos[0] + r * Math.sin(ang), a.pos[1] + 0.1, a.pos[2] - r * Math.cos(ang)};
               }
            }
            case "collarGlow" -> {
               TomeBindingMotion.AnchorData a = anchorRow(ctx);
               yield a != null && !isGone(ctx) && anchorAge(t, ctx) > a.slam - a.from && holding(t, ctx)
                  ? new double[]{a.pos[0], a.pos[1] + 1.4, a.pos[2]}
                  : null;
            }
            case "spikeFlake" -> {
               TomeBindingMotion.AnchorData a = anchorRow(ctx);
               yield a != null && isGone(ctx) && t < 9.0 ? new double[]{a.pos[0], a.pos[1] + 0.4 + 2.6 * hash(whole(t * 4.0), 3), a.pos[2]} : null;
            }
            default -> throw new IllegalArgumentException("no tome_binding path function " + fn);
         };
      }
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "spikeScale" -> spikeScaleAt(t, ctx);
         case "bindScale" -> {
            TomeBindingMotion.ChainGeom g = heldChain(t, ctx);
            yield g != null ? 1.0 + 0.32 * Math.pow(1.0 - clamp01(g.age / 2.5), 2.0) : 1.0;
         }
         default -> throw new IllegalArgumentException("no tome_binding scale function " + fn);
      };
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "linkLook" -> {
            int[] cj = linkOf(ctx);
            TomeBindingMotion.ChainGeom g = chain(t, ctx, cj[0]);
            if (g != null && g.pts != null) {
               double cr = crumbled(g, linkS(cj[1]));
               yield cr > 0.0
                  ? new CloverMoveMotion.Look(6 + Math.min(4, (int)Math.floor(cr * 5.0)), clamp01(0.85 * cr * cr))
                  : (
                     !"held".equals(g.phase)
                        ? new CloverMoveMotion.Look(0, null)
                        : (
                           !(g.age < 1.5) && (!g.row.hasRestrain || !(g.T >= g.row.restrainStart) || !(g.T < g.row.restrainStart + 1.5))
                              ? new CloverMoveMotion.Look(1 + Math.floorMod((int)Math.floor(g.T / 2.0) + cj[1], 4), null)
                              : new CloverMoveMotion.Look(5, null)
                        )
                  );
            } else {
               yield new CloverMoveMotion.Look(0, null);
            }
         }
         case "clawLook" -> {
            int c = (int)ctx.params().num("k", 0.0);
            TomeBindingMotion.ChainGeom g = chain(t, ctx, c);
            if (g != null && g.pts != null) {
               double cr = crumbled(g, 0.0);
               yield cr > 0.0
                  ? new CloverMoveMotion.Look(2 + Math.min(4, (int)Math.floor(cr * 5.0)), clamp01(0.85 * cr * cr))
                  : new CloverMoveMotion.Look("miss".equals(g.phase) && g.age >= 1.2 ? 1 : 0, null);
            } else {
               yield new CloverMoveMotion.Look(0, null);
            }
         }
         case "bindLook" -> {
            TomeBindingMotion.ChainGeom g = heldChain(t, ctx);
            if (g == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else if (g.fall != null) {
               double cr = clamp01(g.fall / 10.0);
               yield new CloverMoveMotion.Look(8 + Math.min(4, (int)Math.floor(cr * 5.0)), clamp01(0.85 * cr * cr));
            } else {
               yield g.age < 2.4
                  ? new CloverMoveMotion.Look(0 + Math.min(2, (int)Math.floor(g.age / 0.8)), null)
                  : (
                     g.row.hasRestrain && g.T >= g.row.restrainStart && g.T < g.row.restrainStart + 2.0
                        ? new CloverMoveMotion.Look(7, null)
                        : new CloverMoveMotion.Look(3 + Math.floorMod((int)Math.floor(g.T / 3.0), 4), null)
                  );
            }
         }
         case "scrapeLook" -> {
            TomeBindingMotion.ChainGeom g = heldChain(t, ctx);
            if (g != null && g.row.dragFrom != null) {
               double d = Math.hypot(g.feet[0] - g.row.dragFrom[0], g.feet[2] - g.row.dragFrom[2]);
               if (g.fall != null) {
                  double f = clamp01(g.fall / 14.0);
                  yield new CloverMoveMotion.Look(8 + Math.min(3, (int)Math.floor(f * 4.0)), clamp01(0.9 * f));
               } else {
                  yield new CloverMoveMotion.Look(Math.max(0, Math.min(7, (int)Math.floor(d / 0.5625) - 1)), null);
               }
            } else {
               yield new CloverMoveMotion.Look(0, null);
            }
         }
         case "spikeLook" -> {
            TomeBindingMotion.AnchorData a = anchorRow(ctx);
            if (a == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else if (isGone(ctx)) {
               double f = clamp01(t / 14.0);
               yield new CloverMoveMotion.Look(10 + Math.min(4, (int)Math.floor(f * 5.0)), clamp01(0.9 * f * f));
            } else {
               double s = anchorAge(t, ctx);
               double T = ctx.start() + t;
               yield s < a.slam - a.from + 3.0
                  ? new CloverMoveMotion.Look(0 + (s < a.slam - a.from ? 0 : 1), null)
                  : new CloverMoveMotion.Look(
                     holding(t, ctx) ? 6 + Math.floorMod((int)Math.floor(T / 2.0), 4) : 2 + Math.floorMod((int)Math.floor(T / 5.0), 4), null
                  );
            }
         }
         case "sealLook" -> {
            TomeBindingMotion.AnchorData a = anchorRow(ctx);
            if (a == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else if (isGone(ctx)) {
               double f = clamp01(t / 16.0);
               yield new CloverMoveMotion.Look(11 + Math.min(4, (int)Math.floor(f * 5.0)), clamp01(0.95 * f * f));
            } else {
               double s = anchorAge(t, ctx) - (a.slam - a.from);
               double T = ctx.start() + t;
               yield s < 4.5
                  ? new CloverMoveMotion.Look(0 + Math.max(0, Math.min(2, (int)Math.floor(s / 1.5))), null)
                  : new CloverMoveMotion.Look(
                     holding(t, ctx) ? 7 + Math.floorMod((int)Math.floor(T / 3.0), 4) : 3 + Math.floorMod((int)Math.floor(T / 6.0), 4), null
                  );
            }
         }
         default -> throw new IllegalArgumentException("no tome_binding lookPath function " + fn);
      };
   }

   private record Along(double[] at, double[] dir) {
   }

   private record AnchorData(double[] pos, double[] mouth, double from, double slam) {
   }

   private record ChainGeom(
      @Nullable double[][] pts,
      double[] cum,
      double L,
      double[] H,
      double[] A,
      double[] dir,
      String phase,
      double age,
      double k,
      TomeBindingMotion.ChainRow row,
      double T,
      @Nullable Double fall,
      @Nullable double[] feet,
      double floor
   ) {
   }

   private record ChainRef(TomeBindingMotion.ChainRow row, double T, @Nullable Double fall) {
   }

   private record ChainRow(
      int chain,
      double[] from,
      double[] to,
      double launch,
      double arrive,
      boolean blocked,
      boolean missed,
      @Nullable Double caught,
      @Nullable double[] dragFrom,
      @Nullable double[] dragTo,
      double dragStart,
      double dragEnd,
      boolean hasRestrain,
      double restrainStart,
      double restrainUntil,
      double until,
      @Nullable double[] liveFeet
   ) {
   }
}
