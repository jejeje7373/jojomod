package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class TomeConfinementMotion implements CloverMoveMotion {
   public static final int SEGMENTS = 10;
   public static final double RADIUS = 4.5;
   public static final double HEIGHT = 4.0;
   public static final int RISE = 3;
   public static final int FADE = 16;
   public static final int BREAK_SHOW = 12;
   public static final double HEALTH = 24.0;
   public static final double FLIGHT = 4.0;
   public static final int SLOTS = 12;
   public static final double SLOT_R = 3.5;
   public static final int FLYERS = 6;
   public static final double PILLAR_TOP = 4.5;
   public static final int GLYPHS = 8;
   private static final double TAU = Math.PI * 2;
   private static final int[][] PREVIEW_HITS = new int[][]{{4, 36, 12}, {4, 52, 12}, {3, 70, 5}, {3, 78, 5}, {3, 86, 5}, {3, 94, 5}, {7, 110, 5}};
   private static final int STONE_HOT = 0;
   private static final int STONE_HOLD = 2;
   private static final int STONE_FLASH = 14;
   private static final int STONE_BREAK = 17;
   private static final int STONE_LOOP = 4;
   private static final int STONE_BREAKS = 5;
   private static final int VEIL_ROLL = 0;
   private static final int VEIL_HOLD = 4;
   private static final int VEIL_FLASH = 16;
   private static final int VEIL_BREAK = 19;
   private static final int VEIL_FADE = 24;
   private static final int VEIL_ROLLS = 4;
   private static final int VEIL_LOOP = 4;
   private static final int VEIL_BREAKS = 5;
   private static final int VEIL_FADES = 4;
   private static final int FLOOR_WRITE = 0;
   private static final int FLOOR_SLAM = 8;
   private static final int FLOOR_HOLD = 11;
   private static final int FLOOR_FADE = 15;
   private static final int FLOOR_WRITES = 8;
   private static final int FLOOR_SLAMS = 3;
   private static final int FLOOR_LOOP = 4;
   private static final int FLOOR_FADES = 5;

   private static double clamp01(double v) {
      return Math.max(0.0, Math.min(1.0, v));
   }

   private static int whole(double t) {
      return (int)Math.floor(t + 1.0E-6);
   }

   private static double[] lift(double[] p, double y) {
      return new double[]{p[0], p[1] + y, p[2]};
   }

   private static double leave(int k) {
      return 0.22 * k;
   }

   private static double land(int k) {
      return 2.15 + 0.3 * k;
   }

   private static double beat(int seg) {
      return 0.5 * (seg * 3 % 5);
   }

   private static double backOut(double u) {
      double c = 1.70158;
      double x = u - 1.0;
      return 1.0 + (c + 1.0) * x * x * x + c * x * x;
   }

   @Nullable
   private static TomeConfinementEnv liveEnv(CloverMoveMotion.Context ctx) {
      return ctx.env() instanceof TomeConfinementEnv env && env.liveConfinement() ? env : null;
   }

   private static double[] previewCentre(CloverMoveMotion.Context ctx) {
      double[] g = ctx.anchor("target_feet", ctx.beat("travel"));
      return new double[]{g[0], 0.0, g[2]};
   }

   private static TomeConfinementMotion.SegRow defaultSegment(
      int i, double[] centre, double from, double holdEnd, double fadeTicks, double health, double max, double fade, boolean broken, double brokenTick
   ) {
      double t0 = (Math.PI * 2) * (i - 0.5) / 10.0;
      double t1 = (Math.PI * 2) * (i + 0.5) / 10.0;
      double[] a = new double[]{centre[0] + 4.5 * Math.sin(t0), centre[1], centre[2] - 4.5 * Math.cos(t0)};
      double[] b = new double[]{centre[0] + 4.5 * Math.sin(t1), centre[1], centre[2] - 4.5 * Math.cos(t1)};
      double[] mid = new double[]{(a[0] + b[0]) * 0.5, a[1], (a[2] + b[2]) * 0.5};
      double l = Math.hypot(centre[0] - mid[0], centre[2] - mid[2]);
      if (l == 0.0) {
         l = 1.0;
      }

      double[] normal = new double[]{(centre[0] - mid[0]) / l, 0.0, (centre[2] - mid[2]) / l};
      return new TomeConfinementMotion.SegRow(
         i, a, b, mid, normal, centre, from, holdEnd, fadeTicks, health, max, health / max, fade, broken, brokenTick, -1, 0.0
      );
   }

   @Nullable
   private static TomeConfinementMotion.SegRow previewRow(int k, int tick, CloverMoveMotion.Context ctx) {
      double from = ctx.beat("impact");
      double holdEnd = ctx.beat("dissipate") - 1.0;
      if (!(tick < from) && !(tick >= holdEnd + 1.0 + 16.0)) {
         double health = 24.0;
         double brokenTick = -1.0;

         for (int[] hit : PREVIEW_HITS) {
            if (hit[0] == k && from + hit[1] <= tick && brokenTick < 0.0) {
               health = Math.max(0.0, health - hit[2]);
               if (health == 0.0) {
                  brokenTick = from + hit[1];
               }
            }
         }

         if (brokenTick >= 0.0 && tick >= brokenTick + 12.0) {
            return null;
         } else {
            double fade = tick <= holdEnd ? 0.0 : Math.min(1.0, (tick - holdEnd) / 16.0);
            return defaultSegment(k, previewCentre(ctx), from, holdEnd, 16.0, health, 24.0, fade, brokenTick >= 0.0, brokenTick);
         }
      } else {
         return null;
      }
   }

   @Nullable
   private static TomeConfinementMotion.SegRow liveRow(TomeConfinementEnv.Arena arena, int k, int tick) {
      if (k >= 0 && k < arena.segments().size()) {
         TomeConfinementEnv.Seg s = arena.segments().get(k);
         if (s.gap()) {
            return null;
         } else {
            double from = arena.riseTick();
            double holdEnd = arena.holdEndTick();
            double fadeT = Math.max(1.0, (double)arena.fadeTicks());
            if (!(tick < from) && !(tick >= holdEnd + 1.0 + fadeT)) {
               boolean broken = s.brokenTick() >= 0;
               if (broken && tick >= s.brokenTick() + 12) {
                  return null;
               } else {
                  double fade = tick <= holdEnd ? 0.0 : Math.min(1.0, (tick - holdEnd) / fadeT);
                  return new TomeConfinementMotion.SegRow(
                     s.seg(),
                     s.a(),
                     s.b(),
                     s.mid(),
                     s.normal(),
                     arena.centre(),
                     from,
                     holdEnd,
                     fadeT,
                     s.health(),
                     s.maxHealth(),
                     s.maxHealth() > 0.0 ? s.health() / s.maxHealth() : 0.0,
                     fade,
                     broken,
                     (double)s.brokenTick(),
                     s.hitTick(),
                     s.hitLost()
                  );
               }
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   @Nullable
   private static TomeConfinementMotion.SegRow rowAt(double t, CloverMoveMotion.Context ctx, int k) {
      TomeConfinementEnv live = liveEnv(ctx);
      int tick = whole(ctx.start() + t);
      if (live != null) {
         TomeConfinementEnv.Arena arena = live.confinementArena();
         return arena == null ? null : liveRow(arena, k, tick);
      } else {
         return previewRow(k, tick, ctx);
      }
   }

   private static List<TomeConfinementMotion.SegRow> castRows(double t, CloverMoveMotion.Context ctx) {
      TomeConfinementEnv live = liveEnv(ctx);
      int tick = whole(ctx.start() + t);
      List<TomeConfinementMotion.SegRow> out = new ArrayList<>(10);
      if (live != null) {
         TomeConfinementEnv.Arena arena = live.confinementArena();
         if (arena == null) {
            return out;
         } else {
            for (int k = 0; k < arena.segments().size(); k++) {
               TomeConfinementMotion.SegRow r = liveRow(arena, k, tick);
               if (r != null) {
                  out.add(r);
               }
            }

            return out;
         }
      } else {
         for (int kx = 0; kx < 10; kx++) {
            TomeConfinementMotion.SegRow r = previewRow(kx, tick, ctx);
            if (r != null) {
               out.add(r);
            }
         }

         return out;
      }
   }

   private static double since(double t, CloverMoveMotion.Context ctx, TomeConfinementMotion.SegRow row) {
      return ctx.start() + t - row.from;
   }

   private static double fadeOf(double t, CloverMoveMotion.Context ctx, TomeConfinementMotion.SegRow row) {
      if (row.fade <= 0.0) {
         return 0.0;
      } else {
         double realT = ctx.start() + t;
         return Math.min(1.0, row.fade + (realT - whole(realT)) / row.fadeTicks);
      }
   }

   @Nullable
   private static TomeConfinementMotion.Blow blow(double t, CloverMoveMotion.Context ctx, int k, int back) {
      TomeConfinementEnv live = liveEnv(ctx);
      TomeConfinementMotion.SegRow now = rowAt(t, ctx, k);
      if (now == null) {
         return null;
      } else if (live != null) {
         if (now.liveHitTick < 0) {
            return null;
         } else {
            double age = ctx.start() + t - now.liveHitTick;
            return age >= 0.0 && age < back ? new TomeConfinementMotion.Blow(age, now.liveHitLost) : null;
         }
      } else {
         for (int d = 0; d < back; d++) {
            TomeConfinementMotion.SegRow before = rowAt(t - d - 1.0, ctx, k);
            if (before == null) {
               return null;
            }

            if (before.health > now.health) {
               return new TomeConfinementMotion.Blow(d + (t - whole(t)), (before.health - now.health) / now.max);
            }

            now = before;
         }

         return null;
      }
   }

   private static double[] mouthOf(CloverMoveMotion.Context ctx) {
      TomeConfinementEnv live = liveEnv(ctx);
      if (live != null) {
         TomeConfinementEnv.Arena a = live.confinementArena();
         if (a != null && a.mouth() != null) {
            return a.mouth();
         }
      }

      double[] h = ctx.anchor("offhand", ctx.start());
      return new double[]{h[0] - 0.04, h[1] + 0.14, h[2] - 0.2};
   }

   private static double[] groundOf(CloverMoveMotion.Context ctx) {
      TomeConfinementEnv live = liveEnv(ctx);
      if (live != null) {
         TomeConfinementEnv.Arena a = live.confinementArena();
         if (a != null) {
            return a.centre();
         }
      }

      return previewCentre(ctx);
   }

   private static double[] slot(int j, double[] centre) {
      double a = (Math.PI * 2) * j / 12.0;
      return new double[]{centre[0] + 3.5 * Math.sin(a), centre[1], centre[2] - 3.5 * Math.cos(a)};
   }

   @Nullable
   private static double[] glyphAt(double t, CloverMoveMotion.Context ctx, int k) {
      double u = (t - leave(k)) / (land(k) - leave(k));
      if (!(u < 0.0) && !(u >= 1.0)) {
         double[] m = mouthOf(ctx);
         double[] g = slot(2 * k, groundOf(ctx));
         double e = u * u * (3.0 - 2.0 * u);
         double s = 0.35 * u + 0.65 * e;
         double liftY = 1.4 + 0.12 * Math.hypot(g[0] - m[0], g[2] - m[2]);
         return new double[]{
            m[0] + (g[0] - m[0]) * s, m[1] + (g[1] + 0.3 - m[1]) * s * s + liftY * 4.0 * u * (1.0 - u) * (1.0 - 0.45 * u), m[2] + (g[2] - m[2]) * s
         };
      } else {
         return null;
      }
   }

   @Nullable
   private static Double raised(double t, CloverMoveMotion.Context ctx, TomeConfinementMotion.SegRow row) {
      double u = (since(t, ctx, row) - beat(row.seg)) / 1.8;
      if (u < 0.0) {
         return null;
      } else {
         double f = fadeOf(t, ctx, row);
         return (u >= 1.0 ? 1.0 : backOut(u)) - f * f * (1.6 - 0.6 * f) * 1.02;
      }
   }

   @Nullable
   private static double[] stoneAt(double t, CloverMoveMotion.Context ctx, int k) {
      TomeConfinementMotion.SegRow row = rowAt(t, ctx, k);
      if (row == null) {
         return null;
      } else {
         Double r = raised(t, ctx, row);
         if (r == null) {
            return null;
         } else {
            double shake = row.fade > 0.0 ? 0.02 * Math.sin(7.0 * (ctx.start() + t) + row.seg) : 0.0;
            return lift(row.mid, (r - 1.0) * 4.65 + shake);
         }
      }
   }

   private static int level(TomeConfinementMotion.SegRow row) {
      int byHp = row.share > 0.6666666666666666 ? 0 : (row.share > 0.3333333333333333 ? 1 : 2);
      int byFade = row.fade > 0.45 ? 2 : (row.fade > 0.0 ? 1 : 0);
      return Math.max(byHp, byFade);
   }

   private static double brokenAge(double t, CloverMoveMotion.Context ctx, TomeConfinementMotion.SegRow row) {
      return ctx.start() + t - row.brokenTick;
   }

   private static int breaking(double t, CloverMoveMotion.Context ctx, TomeConfinementMotion.SegRow row, int n) {
      return Math.max(0, Math.min(n - 1, (int)Math.floor(brokenAge(t, ctx, row) / 12.0 * n)));
   }

   @Nullable
   private static double[] segPoint(String kind, double t, CloverMoveMotion.Context ctx, int j) {
      TomeConfinementMotion.SegRow row = rowAt(t, ctx, j);
      if (row == null) {
         return null;
      } else {
         return switch (kind) {
            case "erupt" -> {
               double s = since(t, ctx, row) - beat(row.seg);
               yield s >= 0.0 && s < 1.6 ? lift(row.a, 0.1) : null;
            }
            case "kerb" -> {
               double s = since(t, ctx, row) - beat(row.seg);
               yield s >= 0.3 && s < 1.8 ? lift(row.mid, 0.1) : null;
            }
            case "foot" -> !row.broken && row.fade == 0.0 && since(t, ctx, row) > 4.0 ? lift(row.mid, 0.6) : null;
            case "script" -> !row.broken && row.fade == 0.0 && since(t, ctx, row) > 5.0 ? lift(row.mid, 2.3) : null;
            case "struck" -> {
               if (row.broken) {
                  yield null;
               } else {
                  TomeConfinementMotion.Blow hit = blow(t, ctx, j, 4);
                  yield hit != null && hit.age < 0.5 + 6.0 * hit.lost ? lift(row.mid, 1.4) : null;
               }
            }
            case "burst" -> row.broken && brokenAge(t, ctx, row) < 3.0 ? lift(row.mid, 1.9) : null;
            case "rubble" -> row.broken && brokenAge(t, ctx, row) < 8.0 ? lift(row.mid, 0.4) : null;
            case "sinking" -> !row.broken && row.fade > 0.0 && row.fade < 0.95 ? lift(row.mid, 0.15) : null;
            case "crown" -> {
               if (!row.broken && !(row.fade <= 0.0)) {
                  double[] p = stoneAt(t, ctx, j);
                  yield p != null ? lift(row.a, p[1] + 4.5) : null;
               } else {
                  yield null;
               }
            }
            default -> null;
         };
      }
   }

   @Nullable
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      int k = (int)ctx.params().num("k", 0.0);
      int under = fn.lastIndexOf(95);
      if (under > 0 && under < fn.length() - 1 && Character.isDigit(fn.charAt(under + 1))) {
         String kind = fn.substring(0, under);
         int idx = Integer.parseInt(fn.substring(under + 1));
         List<double[]> livePts = new ArrayList<>(10);

         for (int j = 0; j < 10; j++) {
            double[] p = segPoint(kind, t, ctx, j);
            if (p != null) {
               livePts.add(p);
            }
         }

         return livePts.isEmpty() ? null : livePts.get(idx % livePts.size());
      } else {
         return switch (fn) {
            case "glyph" -> glyphAt(t, ctx, k);
            case "scriptHead" -> {
               for (int n = 0; n < 6; n++) {
                  int idx = Math.floorMod(whole(t * 4.0) + n, 6);
                  double[] p = glyphAt(t, ctx, idx);
                  if (p != null) {
                     yield p;
                  }
               }

               yield null;
            }
            case "stamped" -> {
               for (int i = 5; i >= 0; i--) {
                  if (t >= land(i) && t < land(i) + 0.7) {
                     yield slot(2 * i, groundOf(ctx));
                  }
               }

               yield null;
            }
            case "floorWrite" -> t >= 0.0 && t < 4.0 ? groundOf(ctx) : null;
            case "floor" -> {
               List<TomeConfinementMotion.SegRow> rows = castRows(t, ctx);
               yield rows.isEmpty() ? null : lift(rows.getFirst().centre, 0.0);
            }
            case "ringMote" -> {
               List<TomeConfinementMotion.SegRow> rows = castRows(t, ctx);
               if (rows.isEmpty()) {
                  yield null;
               } else {
                  double[] c = rows.getFirst().centre;
                  int n = whole(ctx.start() + t);
                  double a = (Math.PI * 2) * (n * 0.382 % 1.0);
                  double r = n % 3 == 0 ? 1.6 : 3.5;
                  yield new double[]{c[0] + r * Math.sin(a), c[1] + 0.1, c[2] - r * Math.cos(a)};
               }
            }
            case "stone" -> stoneAt(t, ctx, k);
            case "inward" -> {
               TomeConfinementMotion.SegRow row = rowAt(t, ctx, k);
               yield row != null ? row.normal : defaultSegment(k, new double[]{0.0, 0.0, -9.0}, 0.0, 0.0, 16.0, 24.0, 24.0, 0.0, false, -1.0).normal;
            }
            case "veil" -> {
               TomeConfinementMotion.SegRow row = rowAt(t, ctx, k);
               if (row != null && !(since(t, ctx, row) < beat(row.seg) + 0.9)) {
                  double f = fadeOf(t, ctx, row);
                  yield lift(row.mid, -1.1 * f * f);
               } else {
                  yield null;
               }
            }
            default -> throw new IllegalArgumentException("no tome_confinement path function " + fn);
         };
      }
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      int k = (int)ctx.params().num("k", 0.0);

      return switch (fn) {
         case "glyphLook" -> new CloverMoveMotion.Look(Math.floorMod(k * 5 + 3, 8), null);
         case "floorWriteLook" -> new CloverMoveMotion.Look(0 + Math.max(0, Math.min(7, (int)Math.floor(t * 2.0))), null);
         case "floorLook" -> {
            List<TomeConfinementMotion.SegRow> rows = castRows(t, ctx);
            TomeConfinementMotion.SegRow row = null;

            for (TomeConfinementMotion.SegRow r : rows) {
               if (row == null || r.fade > row.fade) {
                  row = r;
               }
            }

            double f = row == null ? 0.0 : fadeOf(t, ctx, row);
            if (f > 0.0) {
               yield new CloverMoveMotion.Look(15 + Math.min(4, (int)Math.floor(f * 5.0)), clamp01(0.95 * f * f));
            } else {
               double s = row == null ? t : since(t, ctx, row);
               yield s < 4.5
                  ? new CloverMoveMotion.Look(8 + Math.min(2, (int)Math.floor(s / 1.5)), null)
                  : new CloverMoveMotion.Look(11 + Math.floorMod((int)Math.floor((ctx.start() + t) / 7.0), 4), null);
            }
         }
         case "stoneLook" -> {
            TomeConfinementMotion.SegRow row = rowAt(t, ctx, k);
            if (row == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else if (row.broken) {
               yield new CloverMoveMotion.Look(17 + breaking(t, ctx, row, 5), null);
            } else {
               double s = since(t, ctx, row) - beat(row.seg);
               TomeConfinementMotion.Blow hit = blow(t, ctx, k, 3);
               yield hit != null && hit.age < 2.0
                  ? new CloverMoveMotion.Look(14 + level(row), null)
                  : (
                     s < 4.0
                        ? new CloverMoveMotion.Look(0 + (s < 2.0 ? 0 : 1), null)
                        : new CloverMoveMotion.Look(2 + 4 * level(row) + Math.floorMod((int)Math.floor((ctx.start() + t) / 6.0) + row.seg, 4), null)
                  );
            }
         }
         case "veilLook" -> {
            TomeConfinementMotion.SegRow row = rowAt(t, ctx, k);
            if (row == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else if (row.broken) {
               yield new CloverMoveMotion.Look(19 + breaking(t, ctx, row, 5), null);
            } else {
               double s = since(t, ctx, row) - beat(row.seg) - 0.9;
               double tick = ctx.start() + t;
               TomeConfinementMotion.Blow hit = blow(t, ctx, k, 3);
               if (s < 2.0) {
                  yield new CloverMoveMotion.Look(0 + Math.max(0, Math.min(3, (int)Math.floor(s * 2.0))), null);
               } else {
                  double out = clamp01(1.0 - (row.holdEnd - tick) / 30.0);
                  double f = fadeOf(t, ctx, row);
                  if (f > 0.0) {
                     yield new CloverMoveMotion.Look(24 + Math.min(3, (int)Math.floor(f * 1.15 * 4.0)), clamp01(0.15 + 0.3 * f));
                  } else {
                     double dissolve = 0.2 * out * out;
                     yield hit != null && hit.age < 2.0
                        ? new CloverMoveMotion.Look(16 + level(row), dissolve)
                        : new CloverMoveMotion.Look(4 + 4 * level(row) + Math.floorMod((int)Math.floor(tick / 8.0) + row.seg, 4), dissolve);
                  }
               }
            }
         }
         default -> throw new IllegalArgumentException("no tome_confinement lookPath function " + fn);
      };
   }

   private record Blow(double age, double lost) {
   }

   private record SegRow(
      int seg,
      double[] a,
      double[] b,
      double[] mid,
      double[] normal,
      double[] centre,
      double from,
      double holdEnd,
      double fadeTicks,
      double health,
      double max,
      double share,
      double fade,
      boolean broken,
      double brokenTick,
      int liveHitTick,
      double liveHitLost
   ) {
   }
}
