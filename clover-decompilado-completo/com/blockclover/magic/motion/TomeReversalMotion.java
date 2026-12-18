package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class TomeReversalMotion implements CloverMoveMotion {
   public static final double DISTANCE = 1.5;
   public static final double WIDTH = 3.0;
   public static final double HEIGHT = 1.1;
   public static final int MAX_HELD = 12;
   public static final double ORBIT = 0.75;
   public static final double SPIN = 0.035;
   public static final double DRAW_IN = 3.0;
   public static final double CAME_FROM = 1.0;
   public static final double FORM_TICKS = 4.0;
   public static final double RELEASE_SHOW = 10.0;
   public static final double PULSE_LEN = 4.0;
   public static final double PULSE_W = 3.0;
   public static final double GATE_FORWARD = 0.28;
   public static final double GATE_LIFT = 0.22;
   public static final double RING_RX = 1.24;
   public static final double RING_RY = 0.84;
   public static final double STAGGER = 0.65;
   public static final double FLIGHT = 5.5;
   public static final double IMPACT_TICKS = 3.5;
   private static final double TAU = Math.PI * 2;
   public static final String[] ELEMENTS = new String[]{"fire", "water", "mineral", "wind", "lightning", "mana", "bronze", "light", "ice", "dark"};
   private static final Map<String, Integer> ELEM_INDEX = Map.ofEntries(
      Map.entry("fire", 0),
      Map.entry("water", 1),
      Map.entry("mineral", 2),
      Map.entry("earth", 2),
      Map.entry("stone", 2),
      Map.entry("crystal", 2),
      Map.entry("wind", 3),
      Map.entry("plant", 3),
      Map.entry("lightning", 4),
      Map.entry("mana", 5),
      Map.entry("bronze", 6),
      Map.entry("steel", 6),
      Map.entry("light", 7),
      Map.entry("ice", 8),
      Map.entry("dark", 9),
      Map.entry("smoke", 9),
      Map.entry("shadow", 9)
   );
   private static final int FRAME_FORM = 0;
   private static final int FRAME_HOLD = 4;
   private static final int FRAME_CATCH = 8;
   private static final int FRAME_FULL = 10;
   private static final int FRAME_RELEASE = 14;
   private static final int FRAME_FORMS = 4;
   private static final int FRAME_LOOP = 4;
   private static final int FRAME_CATCHES = 2;
   private static final int FRAME_FULLS = 4;
   private static final int FRAME_RELEASES = 2;
   private static final int PIECE_PER_ELEMENT = 2;
   private static final int PIECE_UNBOUND_BASE = ELEMENTS.length * 2;
   private static final int IMPACT_FRAMES_PER = 3;
   private static final int BURST_COUNT = 6;
   private static final int PULSE_COUNT = 6;
   private static final TomeReversalMotion.PreviewShot[] PREVIEW_SHOTS = new TomeReversalMotion.PreviewShot[]{
      new TomeReversalMotion.PreviewShot(0, 4.0, 6.0, 0, 0, -0.35, 0.2),
      new TomeReversalMotion.PreviewShot(1, 9.0, 7.0, 1, 0, 0.42, 0.14),
      new TomeReversalMotion.PreviewShot(2, 15.0, 0.0, 4, 3, 0.28, 0.24),
      new TomeReversalMotion.PreviewShot(3, 19.0, 5.0, 2, 1, -0.55, 0.12),
      new TomeReversalMotion.PreviewShot(4, 22.0, 0.0, 8, 3, -0.4, -0.04),
      new TomeReversalMotion.PreviewShot(5, 25.0, 6.0, 3, 2, 0.35, 0.18),
      new TomeReversalMotion.PreviewShot(6, 28.0, 5.0, 5, 0, 0.5, 0.08),
      new TomeReversalMotion.PreviewShot(7, 31.0, 5.0, 7, 1, -0.22, 0.22)
   };

   public static int elementIndex(@Nullable String element) {
      return element != null && !element.isEmpty() ? ELEM_INDEX.getOrDefault(element.toLowerCase(Locale.ROOT), 5) : 5;
   }

   private static double clamp01(double v) {
      return Math.max(0.0, Math.min(1.0, v));
   }

   private static int whole(double t) {
      return (int)Math.floor(t + 1.0E-6);
   }

   private static double[] mix3(double[] a, double[] b, double k) {
      return new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
   }

   private static double[] sub(double[] a, double[] b) {
      return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
   }

   private static double[] unit(double[] v) {
      double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
      return l > 1.0E-6 ? new double[]{v[0] / l, v[1] / l, v[2] / l} : new double[]{0.0, 0.0, -1.0};
   }

   @Nullable
   private static TomeReversalEnv liveEnv(CloverMoveMotion.Context ctx) {
      return ctx.env() instanceof TomeReversalEnv env && env.liveReversal() ? env : null;
   }

   private static double[] previewTarget(CloverMoveMotion.Context ctx) {
      double[] g = ctx.anchor("target_feet", ctx.beat("travel"));
      return new double[]{g[0], 1.15, g[2]};
   }

   private static double[] previewOrigin(CloverMoveMotion.Context ctx) {
      double[] c = ctx.anchor("chest", ctx.beat("travel"));
      return new double[]{c[0], 0.0, c[2]};
   }

   private static TomeReversalMotion.SealGeom previewSealGeom(CloverMoveMotion.Context ctx) {
      double[] o = previewOrigin(ctx);
      double[] tg = previewTarget(ctx);
      double[] n = unit(new double[]{tg[0] - o[0], 0.0, tg[2] - o[2]});
      double[] right = new double[]{-n[2], 0.0, n[0]};
      double[] pos = new double[]{o[0] + n[0] * 1.5, o[1] + 1.1, o[2] + n[2] * 1.5};
      return new TomeReversalMotion.SealGeom(pos, n, right, 3.0, tg);
   }

   private static double[] mouthOf(CloverMoveMotion.Context ctx, double tick) {
      double[] h = ctx.anchor("offhand", tick);
      return new double[]{h[0] - 0.04, h[1] + 0.14, h[2] - 0.2};
   }

   private static double[] gatePos(double[] pos, double[] normal, double width, @Nullable Double released, double T) {
      double ws = width / 3.0;
      double kick = 0.0;
      if (released != null) {
         double a = Math.max(0.0, T - released);
         kick = a < 0.5 ? -0.18 * (a / 0.5) : (a < 1.8 ? -0.18 + 0.56 * clamp01((a - 0.5) / 1.1) : 0.38 * (1.0 - 0.45 * clamp01((a - 1.8) / 3.0)));
      }

      double fwd = 0.28 * ws + kick;
      return new double[]{pos[0] + normal[0] * fwd, pos[1] + 0.22 * ws, pos[2] + normal[2] * fwd};
   }

   private static TomeReversalMotion.RingSlot ringSlotPos(TomeReversalMotion.SealGeom S, int slot, double T, @Nullable Double released) {
      double ws = S.width / 3.0;
      double[] gc = gatePos(S.pos, S.normal, S.width, released, T);
      double a = 5.141592653589793 - ((Math.PI * 2) * slot / 12.0 + T * 0.035);
      double rx = 1.24 * ws;
      double ry = 0.84 * ws;
      double radX = Math.cos(a);
      double radY = Math.sin(a);
      return new TomeReversalMotion.RingSlot(
         new double[]{gc[0] + S.right[0] * radX * rx + S.normal[0] * 0.14, gc[1] + radY * ry, gc[2] + S.right[2] * radX * rx + S.normal[2] * 0.14},
         new double[]{S.right[0] * radX, radY, S.right[2] * radX}
      );
   }

   private static TomeReversalMotion.PieceData previewShotRow(TomeReversalMotion.PreviewShot shot, CloverMoveMotion.Context ctx, double T) {
      TomeReversalMotion.SealGeom S = previewSealGeom(ctx);
      double open = ctx.beat("impact");
      double rel = ctx.beat("dissipate");
      double from = open + shot.catchAt;
      double[] gc = gatePos(S.pos, S.normal, S.width, null, T);
      double[] caughtAt = new double[]{gc[0] + S.right[0] * shot.side, gc[1] + shot.yOff, gc[2] + S.right[2] * shot.side};
      double[] came = new double[]{caughtAt[0] + S.normal[0] * 1.0, caughtAt[1], caughtAt[2] + S.normal[2] * 1.0};
      double[] slotPt = ringSlotPos(S, shot.slot, T, T >= rel ? rel : null).pos;
      double k = clamp01((T - from) / 3.0);
      double[] start = shot.kind == 3 ? came : caughtAt;
      double[] pos = mix3(start, slotPt, k);
      return new TomeReversalMotion.PieceData(shot.slot, from, shot.elemIdx, shot.kind, caughtAt, came, pos, S, T);
   }

   @Nullable
   private static TomeReversalMotion.SealData sealRow(double t, CloverMoveMotion.Context ctx) {
      TomeReversalEnv live = liveEnv(ctx);
      double T = ctx.start() + t;
      if (live == null) {
         double form = ctx.beat("travel");
         double open = ctx.beat("impact");
         double until = ctx.beat("dissipate");
         if (!(T < form) && !(T > until + 5.2)) {
            TomeReversalMotion.SealGeom S = previewSealGeom(ctx);
            List<TomeReversalMotion.PieceData> pieces = new ArrayList<>();
            double lastCatch = -999.0;

            for (TomeReversalMotion.PreviewShot sh : PREVIEW_SHOTS) {
               double from = open + sh.catchAt;
               if (from <= T) {
                  lastCatch = Math.max(lastCatch, from);
                  if (T < until + sh.slot * 0.65) {
                     pieces.add(previewShotRow(sh, ctx, T));
                  }
               }
            }

            return new TomeReversalMotion.SealData(
               S.pos,
               S.normal,
               S.right,
               3.0,
               form,
               open,
               until,
               clamp01((T - form) / Math.max(1.0, open - form)),
               pieces.size(),
               T >= until ? until : null,
               mouthOf(ctx, T),
               T,
               pieces,
               lastCatch
            );
         } else {
            return null;
         }
      } else {
         TomeReversalEnv.Seal s = live.reversalSeal(T);
         if (s == null) {
            return null;
         } else if (T < s.form()) {
            return null;
         } else if (s.releasedAt() >= 0 && T > s.releasedAt() + 5.2) {
            return null;
         } else if (s.releasedAt() < 0 && T > s.until() + 5.2) {
            return null;
         } else {
            double k = clamp01((T - s.form()) / Math.max(1.0, s.open() - s.form()));
            Double rel = s.releasedAt() >= 0 && T >= s.releasedAt() ? (double)s.releasedAt() : null;
            TomeReversalMotion.SealGeom geom = new TomeReversalMotion.SealGeom(s.pos(), s.normal(), s.right(), s.width(), new double[3]);
            List<TomeReversalMotion.PieceData> pieces = new ArrayList<>(s.pieces().size());

            for (TomeReversalEnv.Piece p : s.pieces()) {
               if (!(T < p.caughtAt()) && (rel == null || !(T >= rel + p.slot() * 0.22))) {
                  double[] slotPt = ringSlotPos(geom, p.slot(), T, rel).pos;
                  double pk = clamp01((T - p.caughtAt()) / 3.0);
                  double[] start = p.pieceKind() == 3 ? p.camePos() : p.caughtAtPos();
                  pieces.add(
                     new TomeReversalMotion.PieceData(
                        p.slot(), (double)p.caughtAt(), p.elementIdx(), p.pieceKind(), p.caughtAtPos(), p.camePos(), mix3(start, slotPt, pk), geom, T
                     )
                  );
               }
            }

            double[] mouth = s.mouth() != null ? s.mouth() : mouthOf(ctx, T);
            return new TomeReversalMotion.SealData(
               s.pos(), s.normal(), s.right(), s.width(), s.form(), s.open(), s.until(), k, s.held(), rel, mouth, T, pieces, s.lastCatch()
            );
         }
      }
   }

   private static double[] sealCenter(TomeReversalMotion.SealData row) {
      double[] target = gatePos(row.pos, row.normal, row.width, row.released, row.T);
      if (!(row.k >= 1.0) && row.mouth != null) {
         double e = 1.0 - Math.pow(1.0 - row.k, 3.0);
         return mix3(row.mouth, target, e);
      } else {
         return target;
      }
   }

   private static int sealPhaseFrame(TomeReversalMotion.SealData r) {
      if (r.k < 1.0) {
         return 0 + Math.min(3, (int)Math.floor(r.k * 4.0));
      } else if (r.released != null) {
         return 14 + Math.min(1, (int)Math.floor(clamp01((r.T - r.released) / 2.5) * 2.0));
      } else {
         double catchAge = r.T - r.lastCatch;
         if (catchAge >= 0.0 && catchAge < 2.2) {
            return 8 + Math.min(1, (int)Math.floor(catchAge / 1.1));
         } else {
            return r.held >= 9 ? 10 + Math.floorMod((int)Math.floor(r.T / 3.0), 4) : 4 + Math.floorMod((int)Math.floor(r.T / 5.0), 4);
         }
      }
   }

   private static double releaseDissolve(@Nullable TomeReversalMotion.SealData r) {
      return r != null && r.released != null ? clamp01((r.T - r.released - 3.2) / 2.0) : 0.0;
   }

   @Nullable
   private static TomeReversalMotion.PieceData pieceRow(double t, CloverMoveMotion.Context ctx, int kIndex) {
      TomeReversalEnv live = liveEnv(ctx);
      double T = ctx.start() + t;
      if (live == null) {
         if (kIndex >= 0 && kIndex < PREVIEW_SHOTS.length) {
            TomeReversalMotion.PreviewShot shot = PREVIEW_SHOTS[kIndex];
            double from = ctx.beat("impact") + shot.catchAt;
            double launchT = ctx.beat("dissipate") + shot.slot * 0.65;
            return !(T < from) && !(T >= launchT) ? previewShotRow(shot, ctx, T) : null;
         } else {
            return null;
         }
      } else {
         TomeReversalEnv.Seal s = live.reversalSeal(T);
         if (s != null && kIndex >= 0 && kIndex < s.pieces().size()) {
            TomeReversalEnv.Piece p = s.pieces().get(kIndex);
            if (T < p.caughtAt()) {
               return null;
            } else if (s.releasedAt() >= 0 && T >= s.releasedAt() + p.slot() * 0.22) {
               return null;
            } else {
               TomeReversalMotion.SealGeom S = new TomeReversalMotion.SealGeom(s.pos(), s.normal(), s.right(), s.width(), new double[3]);
               Double rel = s.releasedAt() >= 0 && T >= s.releasedAt() ? (double)s.releasedAt() : null;
               double[] slotPt = ringSlotPos(S, p.slot(), T, rel).pos;
               double k = clamp01((T - p.caughtAt()) / 3.0);
               double[] start = p.pieceKind() == 3 ? p.camePos() : p.caughtAtPos();
               return new TomeReversalMotion.PieceData(
                  p.slot(), (double)p.caughtAt(), p.elementIdx(), p.pieceKind(), p.caughtAtPos(), p.camePos(), mix3(start, slotPt, k), S, T
               );
            }
         } else {
            return null;
         }
      }
   }

   private static double[] volleyCurve(TomeReversalMotion.SealGeom S, int slot, double launchT, double u) {
      TomeReversalMotion.RingSlot rs = ringSlotPos(S, slot, launchT, launchT);
      double[] base = mix3(rs.pos, S.target, u);
      double bow = Math.sin(Math.PI * u) * (1.0 - 0.35 * u) * 0.85;
      return new double[]{base[0] + rs.radial[0] * bow, Math.max(0.35, base[1] + rs.radial[1] * bow), base[2] + rs.radial[2] * bow};
   }

   @Nullable
   private static TomeReversalMotion.VolleySample volleySample(double t, CloverMoveMotion.Context ctx, int kIndex) {
      TomeReversalEnv live = liveEnv(ctx);
      double T = ctx.start() + t;
      if (live != null) {
         TomeReversalEnv.Seal s = live.reversalSeal(T);
         if (s != null && s.releasedAt() >= 0 && !s.emptyPulse() && kIndex >= 0 && kIndex < s.pieces().size()) {
            TomeReversalEnv.Piece p = s.pieces().get(kIndex);
            double age = T - ctx.beat("dissipate") - kIndex * 0.22;
            if (!(age < 0.0) && !(age > 16.0)) {
               double[] d = unit(p.launchDir());
               double travel = age * (p.speed() > 0.05 ? p.speed() : 1.4);
               double[] pos = new double[]{
                  p.launchFrom()[0] + d[0] * travel, Math.max(0.38, p.launchFrom()[1] + d[1] * travel), p.launchFrom()[2] + d[2] * travel
               };
               return new TomeReversalMotion.VolleySample(pos, d, clamp01(age / 7.0), p.elementIdx(), p.pieceKind());
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else if (kIndex >= 0 && kIndex < PREVIEW_SHOTS.length) {
         TomeReversalMotion.PreviewShot shot = PREVIEW_SHOTS[kIndex];
         double rel = ctx.beat("dissipate");
         double launchT = rel + shot.slot * 0.65;
         double age = T - launchT;
         if (!(age < 0.0) && !(age > 5.5)) {
            TomeReversalMotion.SealGeom S = previewSealGeom(ctx);
            double u = clamp01(age / 5.5);
            double[] p = volleyCurve(S, shot.slot, launchT, u);
            double[] pPrev = volleyCurve(S, shot.slot, launchT, Math.max(0.0, u - 0.04));
            double[] pNext = volleyCurve(S, shot.slot, launchT, Math.min(1.0, u + 0.04));
            return new TomeReversalMotion.VolleySample(p, unit(sub(pNext, pPrev)), u, shot.elemIdx, shot.kind);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   @Nullable
   private static TomeReversalMotion.TrailSample trailSample(double t, CloverMoveMotion.Context ctx, int kIndex) {
      TomeReversalEnv live = liveEnv(ctx);
      double T = ctx.start() + t;
      if (live != null) {
         TomeReversalEnv.Seal s = live.reversalSeal(T);
         if (s != null && s.releasedAt() >= 0 && !s.emptyPulse() && kIndex >= 0 && kIndex < s.pieces().size()) {
            TomeReversalEnv.Piece p = s.pieces().get(kIndex);
            double age = T - ctx.beat("dissipate") - kIndex * 0.22;
            if (!(age < 0.15) && !(age > 16.0)) {
               double[] d = unit(p.launchDir());
               double travel = Math.max(0.0, age * (p.speed() > 0.05 ? p.speed() : 1.4) - 0.52);
               double[] pos = new double[]{
                  p.launchFrom()[0] + d[0] * travel, Math.max(0.38, p.launchFrom()[1] + d[1] * travel), p.launchFrom()[2] + d[2] * travel
               };
               return new TomeReversalMotion.TrailSample(pos, d, p.elementIdx(), Math.max(0.4, 1.1 - 0.08 * age));
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         TomeReversalMotion.VolleySample v = volleySample(t, ctx, kIndex);
         if (v != null && !(v.u < 0.02)) {
            double back = 0.55;
            return new TomeReversalMotion.TrailSample(
               new double[]{v.pos[0] - v.dir[0] * back, v.pos[1] - v.dir[1] * back, v.pos[2] - v.dir[2] * back},
               v.dir,
               v.elemIdx,
               Math.min(1.25, 0.5 + 1.2 * v.u)
            );
         } else {
            return null;
         }
      }
   }

   @Nullable
   private static TomeReversalMotion.ImpactSample impactSample(double t, CloverMoveMotion.Context ctx, int kIndex) {
      if (liveEnv(ctx) != null) {
         return null;
      } else if (kIndex >= 0 && kIndex < PREVIEW_SHOTS.length) {
         TomeReversalMotion.PreviewShot shot = PREVIEW_SHOTS[kIndex];
         double T = ctx.start() + t;
         double hitT = ctx.beat("dissipate") + shot.slot * 0.65 + 5.5;
         double age = T - hitT;
         if (!(age < 0.0) && !(age >= 3.5)) {
            TomeReversalMotion.SealGeom S = previewSealGeom(ctx);
            double a = shot.slot * 2.1;
            double off = 0.22;
            double[] pos = new double[]{
               S.target[0] + S.right[0] * Math.cos(a) * off, S.target[1] + Math.sin(a) * off * 0.8, S.target[2] + S.right[2] * Math.cos(a) * off
            };
            return new TomeReversalMotion.ImpactSample(pos, S.normal, age, clamp01(age / 3.5), shot.elemIdx);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   @Nullable
   private static TomeReversalMotion.ReleaseData releaseRow(double t, CloverMoveMotion.Context ctx) {
      TomeReversalEnv live = liveEnv(ctx);
      double T = ctx.start() + t;
      if (live != null) {
         TomeReversalEnv.Seal s = live.reversalSeal(T);
         if (s != null && s.releasedAt() >= 0 && !s.emptyPulse()) {
            double age = T - ctx.beat("dissipate");
            if (!(age < 0.0) && !(age >= 10.0)) {
               double[] d = unit(s.relDir());
               double[] pos = new double[]{s.relPos()[0] + d[0] * 0.28, s.relPos()[1] + 0.22, s.relPos()[2] + d[2] * 0.28};
               return new TomeReversalMotion.ReleaseData(pos, d, age);
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         double rel = ctx.beat("dissipate");
         if (!(T < rel) && !(T >= rel + 10.0)) {
            TomeReversalMotion.SealGeom S = previewSealGeom(ctx);
            return new TomeReversalMotion.ReleaseData(gatePos(S.pos, S.normal, S.width, rel, T), unit(sub(S.target, S.pos)), T - rel);
         } else {
            return null;
         }
      }
   }

   @Nullable
   private static TomeReversalMotion.PulseData pulseRow(double t, CloverMoveMotion.Context ctx) {
      TomeReversalEnv live = liveEnv(ctx);
      if (live == null) {
         return null;
      } else {
         double T = ctx.start() + t;
         TomeReversalEnv.Seal s = live.reversalSeal(T);
         if (s != null && s.releasedAt() >= 0 && s.emptyPulse()) {
            double age = T - ctx.beat("dissipate");
            return !(age < 0.0) && !(age >= 10.0)
               ? new TomeReversalMotion.PulseData(new double[]{s.relPos()[0], s.relPos()[1] + 0.22, s.relPos()[2]}, unit(s.relDir()), 4.0, age)
               : null;
         } else {
            return null;
         }
      }
   }

   @Nullable
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      int k = (int)ctx.params().num("k", 0.0);

      return switch (fn) {
         case "seal" -> {
            TomeReversalMotion.SealData r = sealRow(t, ctx);
            if (r == null) {
               yield null;
            } else {
               double[] p = sealCenter(r);
               double bob = r.k >= 1.0 && r.released == null ? 0.025 * Math.sin(0.2 * (r.T - r.open)) : 0.0;
               yield new double[]{p[0], p[1] + bob, p[2]};
            }
         }
         case "sealDir" -> {
            TomeReversalMotion.SealData r = sealRow(t, ctx);
            yield r != null ? r.normal : new double[]{0.0, 0.0, -1.0};
         }
         case "piece" -> {
            TomeReversalMotion.PieceData p = pieceRow(t, ctx, k);
            if (p == null) {
               yield null;
            } else {
               double age = Math.max(0.0, p.T - p.from);
               double ck = clamp01(age / 3.0);
               double swirl = (1.0 - ck) * Math.sin(ck * Math.PI) * 0.16;
               yield new double[]{p.pos[0], Math.max(0.38, p.pos[1] + swirl), p.pos[2]};
            }
         }
         case "pieceDir" -> {
            TomeReversalMotion.PieceData p = pieceRow(t, ctx, k);
            if (p == null) {
               yield new double[]{0.0, 0.0, -1.0};
            } else {
               double[] n = p.seal.normal;
               double[] r = p.seal.right;
               double sway = 0.26 * Math.sin((p.T - p.from) * 0.18 + p.slot * 1.15);
               double nod = 0.1 * Math.cos((p.T - p.from) * 0.14 + p.slot * 0.8);
               yield unit(new double[]{n[0] + r[0] * sway, nod, n[2] + r[2] * sway});
            }
         }
         case "laneDraw" -> {
            TomeReversalMotion.PieceData p = pieceRow(t, ctx, k);
            if (p != null && p.kind == 3) {
               double age = p.T - p.from;
               if (!(age < 0.0) && !(age >= 3.5)) {
                  double ck = clamp01(age / 3.0);
                  yield mix3(p.came, p.caughtAt, 0.3 + 0.7 * ck);
               } else {
                  yield null;
               }
            } else {
               yield null;
            }
         }
         case "laneDrawDir" -> {
            TomeReversalMotion.PieceData p = pieceRow(t, ctx, k);
            yield p != null ? unit(sub(p.caughtAt, p.came)) : new double[]{0.0, 0.0, -1.0};
         }
         case "incoming" -> {
            if (liveEnv(ctx) != null) {
               yield null;
            } else if (k >= 0 && k < PREVIEW_SHOTS.length) {
               TomeReversalMotion.PreviewShot shot = PREVIEW_SHOTS[k];
               if (shot.flyTicks <= 0.0) {
                  yield null;
               } else {
                  double T = ctx.start() + t;
                  double catchTick = ctx.beat("impact") + shot.catchAt;
                  double startTick = catchTick - shot.flyTicks;
                  if (!(T < startTick) && !(T >= catchTick)) {
                     TomeReversalMotion.SealGeom S = previewSealGeom(ctx);
                     double[] gc = gatePos(S.pos, S.normal, S.width, null, T);
                     double u = clamp01((T - startTick) / shot.flyTicks);
                     double[] end = new double[]{gc[0] + S.right[0] * shot.side, gc[1] + shot.yOff, gc[2] + S.right[2] * shot.side};
                     double[] from = new double[]{
                        S.target[0] + S.right[0] * shot.side * 1.4, S.target[1] + shot.yOff, S.target[2] + S.right[2] * shot.side * 1.4
                     };
                     yield mix3(from, end, u);
                  } else {
                     yield null;
                  }
               }
            } else {
               yield null;
            }
         }
         case "incomingDir" -> {
            if (liveEnv(ctx) != null) {
               yield new double[]{0.0, 0.0, -1.0};
            } else {
               TomeReversalMotion.SealGeom S = previewSealGeom(ctx);
               yield new double[]{-S.normal[0], 0.0, -S.normal[2]};
            }
         }
         case "volley" -> {
            TomeReversalMotion.VolleySample v = volleySample(t, ctx, k);
            yield v != null ? v.pos : null;
         }
         case "volleyDir" -> {
            TomeReversalMotion.VolleySample v = volleySample(t, ctx, k);
            yield v != null ? v.dir : new double[]{0.0, 0.0, -1.0};
         }
         case "volleyTrailModel" -> {
            TomeReversalMotion.TrailSample s = trailSample(t, ctx, k);
            yield s != null ? s.pos : null;
         }
         case "volleyTrailDir" -> {
            TomeReversalMotion.TrailSample s = trailSample(t, ctx, k);
            yield s != null ? s.dir : new double[]{0.0, 0.0, -1.0};
         }
         case "impact" -> {
            TomeReversalMotion.ImpactSample s = impactSample(t, ctx, k);
            yield s != null ? s.pos : null;
         }
         case "impactDir" -> {
            TomeReversalMotion.ImpactSample s = impactSample(t, ctx, k);
            yield s != null ? s.dir : new double[]{0.0, 0.0, -1.0};
         }
         case "releaseBurst" -> {
            TomeReversalMotion.ReleaseData r = releaseRow(t, ctx);
            if (r == null) {
               yield null;
            } else {
               double push = 0.25 + 2.1 * clamp01(r.age / 5.0);
               yield new double[]{r.pos[0] + r.dir[0] * push, r.pos[1] + r.dir[1] * push, r.pos[2] + r.dir[2] * push};
            }
         }
         case "releaseBurstDir" -> {
            TomeReversalMotion.ReleaseData r = releaseRow(t, ctx);
            yield r != null ? r.dir : new double[]{0.0, 0.0, -1.0};
         }
         case "emptyPulse" -> {
            TomeReversalMotion.PulseData r = pulseRow(t, ctx);
            if (r == null) {
               yield null;
            } else {
               double u = clamp01(r.age / 8.0);
               double d = r.length * (1.0 - (1.0 - u) * (1.0 - u));
               yield new double[]{r.pos[0] + r.dir[0] * d, r.pos[1], r.pos[2] + r.dir[2] * d};
            }
         }
         case "emptyPulseDir" -> {
            TomeReversalMotion.PulseData r = pulseRow(t, ctx);
            yield r != null ? r.dir : new double[]{0.0, 0.0, -1.0};
         }
         case "sealEdge" -> {
            TomeReversalMotion.SealData r = sealRow(t, ctx);
            if (r != null && r.released == null) {
               double[] p = sealCenter(r);
               double a = whole(r.T * 2.0) * 1.17 % (Math.PI * 2);
               double ws = r.width / 3.0;
               yield new double[]{p[0] + r.right[0] * Math.cos(a) * 1.24 * ws, p[1] + Math.sin(a) * 0.84 * ws, p[2] + r.right[2] * Math.cos(a) * 1.24 * ws};
            } else {
               yield null;
            }
         }
         case "sealFormDust" -> {
            TomeReversalMotion.SealData r = sealRow(t, ctx);
            yield r != null && r.k < 1.0 ? sealCenter(r) : null;
         }
         case "catchFlash" -> {
            TomeReversalMotion.SealData r = sealRow(t, ctx);
            if (r != null && r.released == null) {
               double age = r.T - r.lastCatch;
               if (!(age < 0.0) && !(age >= 1.6)) {
                  TomeReversalMotion.PieceData latest = null;

                  for (TomeReversalMotion.PieceData p : r.pieces) {
                     if (latest == null || p.from >= latest.from) {
                        latest = p;
                     }
                  }

                  yield latest != null ? latest.caughtAt : sealCenter(r);
               } else {
                  yield null;
               }
            } else {
               yield null;
            }
         }
         case "pieceOrbitSpark" -> {
            TomeReversalEnv live = liveEnv(ctx);
            if (live != null) {
               TomeReversalMotion.SealData r = sealRow(t, ctx);
               yield r != null && !r.pieces.isEmpty() ? r.pieces.get(Math.floorMod(whole(t * 2.0), r.pieces.size())).pos : null;
            } else {
               List<double[]> livePts = new ArrayList<>();

               for (int i = 0; i < PREVIEW_SHOTS.length; i++) {
                  TomeReversalMotion.PieceData p = pieceRow(t, ctx, i);
                  if (p != null) {
                     livePts.add(p.pos);
                  }
               }

               yield livePts.isEmpty() ? null : livePts.get(Math.floorMod(whole(t * 2.0), livePts.size()));
            }
         }
         case "releaseOrigin" -> {
            TomeReversalMotion.ReleaseData r = releaseRow(t, ctx);
            yield r != null && r.age < 4.5 ? r.pos : null;
         }
         case "pulseOrigin" -> {
            TomeReversalMotion.PulseData r = pulseRow(t, ctx);
            yield r != null && r.age < 5.0 ? this.path("emptyPulse", t, ctx) : null;
         }
         case "volleySpark" -> {
            if (liveEnv(ctx) != null) {
               yield null;
            } else {
               List<double[]> livePts = new ArrayList<>();

               for (int i = 0; i < PREVIEW_SHOTS.length; i++) {
                  TomeReversalMotion.VolleySample v = volleySample(t, ctx, i);
                  if (v != null) {
                     livePts.add(v.pos);
                  }
               }

               yield livePts.isEmpty() ? null : livePts.get(Math.floorMod(whole(t * 3.0), livePts.size()));
            }
         }
         case "impactSpark" -> {
            if (liveEnv(ctx) != null) {
               yield null;
            } else {
               List<double[]> livePts = new ArrayList<>();

               for (int i = 0; i < PREVIEW_SHOTS.length; i++) {
                  TomeReversalMotion.ImpactSample s = impactSample(t, ctx, i);
                  if (s != null && s.age < 1.6) {
                     livePts.add(s.pos);
                  }
               }

               yield livePts.isEmpty() ? null : livePts.get(Math.floorMod(whole(t * 3.0), livePts.size()));
            }
         }
         default -> throw new IllegalArgumentException("no tome_reversal path function " + fn);
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      int k = (int)ctx.params().num("k", 0.0);

      return switch (fn) {
         case "sealScale" -> {
            TomeReversalMotion.SealData r = sealRow(t, ctx);
            if (r == null) {
               yield 1.0;
            } else {
               double ws = r.width / 3.0;
               if (r.k < 1.0) {
                  yield ws * (0.28 + 0.72 * (1.0 - (1.0 - r.k) * (1.0 - r.k)));
               } else if (r.released != null) {
                  double a = Math.max(0.0, r.T - r.released);
                  double kick = a < 1.5 ? 1.0 + 0.12 * Math.sin(a / 1.5 * Math.PI) : Math.max(0.75, 1.0 - 0.25 * clamp01((a - 3.2) / 2.0));
                  yield ws * kick;
               } else {
                  double catchAge = r.T - r.lastCatch;
                  yield ws * (catchAge >= 0.0 && catchAge < 2.2 ? 1.0 + 0.04 * (1.0 - catchAge / 2.2) : 1.0);
               }
            }
         }
         case "pieceScale" -> {
            TomeReversalMotion.PieceData p = pieceRow(t, ctx, k);
            if (p == null) {
               yield 1.0;
            } else {
               double base = p.kind == 2 ? 0.82 : (p.kind == 1 ? 0.72 : (p.kind == 3 ? 0.76 : 0.78));
               double age = Math.max(0.0, p.T - p.from);
               double pop = age < 1.5 ? 1.18 - 0.18 * (age / 1.5) : 1.0;
               yield base * pop;
            }
         }
         case "laneDrawScale" -> {
            TomeReversalMotion.PieceData p = pieceRow(t, ctx, k);
            if (p == null) {
               yield 0.01;
            } else {
               double ck = clamp01((p.T - p.from) / 3.0);
               yield Math.max(0.15, 1.1 - 0.8 * ck);
            }
         }
         case "incomingScale" -> {
            if (k >= 0 && k < PREVIEW_SHOTS.length) {
               int kind = PREVIEW_SHOTS[k].kind;
               yield kind == 2 ? 0.92 : (kind == 1 ? 0.8 : 0.86);
            } else {
               yield 0.86;
            }
         }
         case "volleyScale" -> {
            TomeReversalMotion.VolleySample v = volleySample(t, ctx, k);
            if (v == null) {
               yield 1.0;
            } else {
               double base = v.kind == 2 ? 0.92 : (v.kind == 1 ? 0.8 : 0.86);
               yield base * (1.02 + 0.16 * Math.sin(Math.PI * v.u));
            }
         }
         case "volleyTrailScale" -> {
            TomeReversalMotion.TrailSample s = trailSample(t, ctx, k);
            yield s != null ? s.scale : 0.5;
         }
         case "impactScale" -> {
            TomeReversalMotion.ImpactSample s = impactSample(t, ctx, k);
            yield s != null ? 0.56 + 0.44 * (1.0 - (1.0 - s.k) * (1.0 - s.k)) : 0.5;
         }
         case "releaseBurstScale" -> {
            TomeReversalMotion.ReleaseData r = releaseRow(t, ctx);
            if (r == null) {
               yield 0.5;
            } else {
               double u = clamp01(r.age / 6.0);
               yield 0.78 + 0.72 * (1.0 - (1.0 - u) * (1.0 - u));
            }
         }
         case "emptyPulseScale" -> {
            TomeReversalMotion.PulseData r = pulseRow(t, ctx);
            yield r != null ? 0.78 + 0.24 * clamp01(r.age / 6.0) : 0.5;
         }
         default -> throw new IllegalArgumentException("no tome_reversal scale function " + fn);
      };
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      int k = (int)ctx.params().num("k", 0.0);

      return switch (fn) {
         case "frameLook", "veilLook" -> {
            TomeReversalMotion.SealData r = sealRow(t, ctx);
            yield new CloverMoveMotion.Look(r != null ? sealPhaseFrame(r) : 0, releaseDissolve(r));
         }
         case "tallyLook" -> {
            TomeReversalMotion.SealData r = sealRow(t, ctx);
            yield new CloverMoveMotion.Look(r != null ? Math.max(0, Math.min(12, r.held)) : 0, releaseDissolve(r));
         }
         case "pieceLook" -> {
            TomeReversalMotion.PieceData p = pieceRow(t, ctx, k);
            if (p == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else {
               int phase = Math.floorMod((int)Math.floor((p.T - p.from) / 3.0 + p.slot), 2);
               yield new CloverMoveMotion.Look(p.elemIdx * 2 + phase, null);
            }
         }
         case "laneDrawLook" -> {
            TomeReversalMotion.PieceData p = pieceRow(t, ctx, k);
            yield new CloverMoveMotion.Look(p != null ? p.elemIdx : 0, null);
         }
         case "incomingLook" -> {
            int idx = k >= 0 && k < PREVIEW_SHOTS.length ? PREVIEW_SHOTS[k].elemIdx : 0;
            yield new CloverMoveMotion.Look(PIECE_UNBOUND_BASE + idx, null);
         }
         case "volleyLook" -> {
            TomeReversalMotion.VolleySample v = volleySample(t, ctx, k);
            yield new CloverMoveMotion.Look(PIECE_UNBOUND_BASE + (v != null ? v.elemIdx : 0), null);
         }
         case "volleyTrailLook" -> {
            TomeReversalMotion.TrailSample s = trailSample(t, ctx, k);
            yield new CloverMoveMotion.Look(s != null ? s.elemIdx : 0, null);
         }
         case "impactLook" -> {
            TomeReversalMotion.ImpactSample s = impactSample(t, ctx, k);
            if (s == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else {
               int f = Math.min(2, (int)Math.floor(s.k * 3.0));
               yield new CloverMoveMotion.Look(s.elemIdx * 3 + f, clamp01(s.k * s.k * 0.85));
            }
         }
         case "releaseBurstLook" -> {
            TomeReversalMotion.ReleaseData r = releaseRow(t, ctx);
            if (r == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else {
               double ck = clamp01(r.age / 10.0);
               yield new CloverMoveMotion.Look(Math.min(5, (int)Math.floor(ck * 6.0)), clamp01(ck * ck * 0.9));
            }
         }
         case "emptyPulseLook" -> {
            TomeReversalMotion.PulseData r = pulseRow(t, ctx);
            if (r == null) {
               yield new CloverMoveMotion.Look(0, null);
            } else {
               double ck = clamp01(r.age / 10.0);
               yield new CloverMoveMotion.Look(Math.min(5, (int)Math.floor(ck * 6.0)), clamp01(ck * 0.85));
            }
         }
         default -> throw new IllegalArgumentException("no tome_reversal lookPath function " + fn);
      };
   }

   private record ImpactSample(double[] pos, double[] dir, double age, double k, int elemIdx) {
   }

   private record PieceData(
      int slot, double from, int elemIdx, int kind, double[] caughtAt, double[] came, double[] pos, TomeReversalMotion.SealGeom seal, double T
   ) {
   }

   private record PreviewShot(int slot, double catchAt, double flyTicks, int elemIdx, int kind, double side, double yOff) {
   }

   private record PulseData(double[] pos, double[] dir, double length, double age) {
   }

   private record ReleaseData(double[] pos, double[] dir, double age) {
   }

   private record RingSlot(double[] pos, double[] radial) {
   }

   private record SealData(
      double[] pos,
      double[] normal,
      double[] right,
      double width,
      double form,
      double open,
      double until,
      double k,
      int held,
      @Nullable Double released,
      @Nullable double[] mouth,
      double T,
      List<TomeReversalMotion.PieceData> pieces,
      double lastCatch
   ) {
      TomeReversalMotion.SealGeom geom() {
         return new TomeReversalMotion.SealGeom(this.pos, this.normal, this.right, this.width, new double[3]);
      }
   }

   private record SealGeom(double[] pos, double[] normal, double[] right, double width, double[] target) {
   }

   private record TrailSample(double[] pos, double[] dir, int elemIdx, double scale) {
   }

   private record VolleySample(double[] pos, double[] dir, double u, int elemIdx, int kind) {
   }
}
