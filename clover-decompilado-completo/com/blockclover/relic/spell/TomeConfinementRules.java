package com.blockclover.relic.spell;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class TomeConfinementRules {
   public static final String MOVE = "tome_confinement";
   private static final double EPS = 1.0E-9;

   private TomeConfinementRules() {
   }

   public static List<TomeConfinementRules.Segment> ringSegments(TomePowerConfig.ConfinementSpec spec, double cx, double cy, double cz) {
      int n = spec.segments();
      double r = spec.radius();
      List<TomeConfinementRules.Segment> out = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         double t0 = (Math.PI * 2) * (i - 0.5) / n;
         double t1 = (Math.PI * 2) * (i + 0.5) / n;
         double ax = cx + r * Math.sin(t0);
         double az = cz - r * Math.cos(t0);
         double bx = cx + r * Math.sin(t1);
         double bz = cz - r * Math.cos(t1);
         double len = Math.hypot(bx - ax, bz - az);
         double ux = (bx - ax) / len;
         double uz = (bz - az) / len;
         double nx = -uz;
         double nz = ux;
         if ((cx - ax) * nx + (cz - az) * ux < 0.0) {
            nx = -nx;
            nz = -ux;
         }

         out.add(new TomeConfinementRules.Segment(i, ax, cy, az, bx, cy, bz, spec.height(), len, ux, uz, nx, nz, spec.segmentHealth()));
      }

      return out;
   }

   public static TomeConfinementRules.Side sideOf(TomeConfinementRules.Segment s, double px, double pz) {
      double dx = px - s.ax;
      double dz = pz - s.az;
      return new TomeConfinementRules.Side(dx * s.nx + dz * s.nz, dx * s.ux + dz * s.uz);
   }

   public static boolean insideRing(List<TomeConfinementRules.Segment> segments, double px, double pz) {
      for (TomeConfinementRules.Segment s : segments) {
         if (sideOf(s, px, pz).d() <= 0.0) {
            return false;
         }
      }

      return !segments.isEmpty();
   }

   public static double distanceToSegment(double px, double pz, TomeConfinementRules.Segment s) {
      double dx = s.bx - s.ax;
      double dz = s.bz - s.az;
      double l2 = dx * dx + dz * dz;
      double u = l2 < 1.0E-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((px - s.ax) * dx + (pz - s.az) * dz) / l2));
      return Math.hypot(px - (s.ax + dx * u), pz - (s.az + dz * u));
   }

   public static boolean onSlab(double bodyRadius, double thickness, TomeConfinementRules.Segment s, double px, double pz) {
      TomeConfinementRules.Side q = sideOf(s, px, pz);
      return Math.abs(q.d()) < thickness * 0.5 + bodyRadius - 1.0E-9 && q.u() > -bodyRadius - 1.0E-9 && q.u() < s.length + bodyRadius + 1.0E-9;
   }

   public static TomeConfinementRules.RiseOutcome planSegmentRise(
      TomePowerConfig.ConfinementSpec spec,
      double maxDrop,
      TomeConfinementRules.Segment seg,
      List<TomeConfinementRules.Segment> alreadyUp,
      List<TomeConfinementRules.Body> livingBodies,
      TomeConfinementRules.WorldProbe world
   ) {
      double y0 = seg.ay;
      double half = spec.thickness() * 0.5;
      int steps = Math.max(1, (int)Math.ceil(seg.length / spec.sample()));

      for (int k = 0; k <= steps; k++) {
         double u = (double)k / steps;
         double sx = seg.ax + (seg.bx - seg.ax) * u;
         double sz = seg.az + (seg.bz - seg.az) * u;
         if (world.solidColumn(sx, sz, half, y0, y0 + seg.height)) {
            seg.state = TomeConfinementRules.SegmentState.GAP;
            seg.gapReason = TomeConfinementRules.GapReason.TERRAIN;
            return new TomeConfinementRules.RiseOutcome(false, TomeConfinementRules.GapReason.TERRAIN, List.of());
         }
      }

      for (int kx = 0; kx <= steps; kx++) {
         double u = (double)kx / steps;
         double sx = seg.ax + (seg.bx - seg.ax) * u;
         double sz = seg.az + (seg.bz - seg.az) * u;
         if (world.floorAt(sx, sz, y0) < y0 - maxDrop - 1.0E-9) {
            seg.state = TomeConfinementRules.SegmentState.GAP;
            seg.gapReason = TomeConfinementRules.GapReason.DROP;
            return new TomeConfinementRules.RiseOutcome(false, TomeConfinementRules.GapReason.DROP, List.of());
         }
      }

      List<TomeConfinementRules.Nudge> nudges = new ArrayList<>();

      for (TomeConfinementRules.Body b : livingBodies) {
         if (onSlab(b.radius(), spec.thickness(), seg, b.x(), b.z())) {
            TomeConfinementRules.Side q = sideOf(seg, b.x(), b.z());
            double sign = q.d() >= 0.0 ? 1.0 : -1.0;
            double need = half + b.radius() - sign * q.d() + 1.0E-6;
            if (need > spec.nudge() + 1.0E-9) {
               seg.state = TomeConfinementRules.SegmentState.GAP;
               seg.gapReason = TomeConfinementRules.GapReason.BODY;
               return new TomeConfinementRules.RiseOutcome(false, TomeConfinementRules.GapReason.BODY, List.of());
            }

            double tx = b.x() + seg.nx * sign * need;
            double tz = b.z() + seg.nz * sign * need;
            double fy = world.floorAt(tx, tz, b.y());
            boolean hitsOther = false;

            for (TomeConfinementRules.Segment other : alreadyUp) {
               if (other.standing() && onSlab(b.radius(), spec.thickness(), other, tx, tz)) {
                  hitsOther = true;
                  break;
               }
            }

            boolean free = !hitsOther && fy <= b.y() + 1.0E-9 && fy >= b.y() - maxDrop - 1.0E-9 && !world.solidColumn(tx, tz, b.radius(), fy, fy + b.height());
            if (!free) {
               seg.state = TomeConfinementRules.SegmentState.GAP;
               seg.gapReason = TomeConfinementRules.GapReason.BODY;
               return new TomeConfinementRules.RiseOutcome(false, TomeConfinementRules.GapReason.BODY, List.of());
            }

            nudges.add(new TomeConfinementRules.Nudge(b.id(), tx, fy, tz));
         }
      }

      seg.state = TomeConfinementRules.SegmentState.UP;
      seg.gapReason = TomeConfinementRules.GapReason.NONE;
      return new TomeConfinementRules.RiseOutcome(true, TomeConfinementRules.GapReason.NONE, List.copyOf(nudges));
   }

   @Nullable
   public static double[] blockBodyMove(
      List<TomeConfinementRules.Segment> segments,
      double thickness,
      double bodyRadius,
      double fromX,
      double fromZ,
      double toX,
      double toZ,
      double y0,
      double y1
   ) {
      double moveDist = Math.hypot(toX - fromX, toZ - fromZ);
      if (moveDist > 8.0) {
         return null;
      } else {
         double margin = thickness * 0.5 + bodyRadius;

         for (TomeConfinementRules.Segment s : segments) {
            if (s.standing() && !(y1 <= s.ay + 1.0E-9) && !(y0 >= s.ay + s.height - 1.0E-9)) {
               TomeConfinementRules.Side before = sideOf(s, fromX, fromZ);
               TomeConfinementRules.Side after = sideOf(s, toX, toZ);
               boolean crossed = before.d() > 0.0 && after.d() <= margin || before.d() < 0.0 && after.d() >= -margin;
               boolean enteredSlab = Math.abs(after.d()) < margin - 1.0E-9 && after.u() > -bodyRadius && after.u() < s.length + bodyRadius;
               if (crossed || enteredSlab) {
                  double t = Math.abs(before.d() - after.d()) > 1.0E-9 ? Math.max(0.0, Math.min(1.0, before.d() / (before.d() - after.d()))) : 1.0;
                  double crossU = before.u() + (after.u() - before.u()) * t;
                  if (!(crossU < -bodyRadius - 1.0E-9) && !(crossU > s.length + bodyRadius + 1.0E-9) || enteredSlab) {
                     double side = before.d() >= 0.0 ? 1.0 : -1.0;
                     double safeD = side * (margin + 0.06);
                     double clampedU = after.u();
                     double outX = s.ax + s.ux * clampedU + s.nx * safeD;
                     double outZ = s.az + s.uz * clampedU + s.nz * safeD;
                     return new double[]{outX, outZ};
                  }
               }
            }
         }

         return null;
      }
   }

   @Nullable
   public static TomeConfinementRules.WallHit segmentOnLine(
      List<TomeConfinementRules.Segment> segments, double px, double py, double pz, double qx, double qy, double qz, double padRadius
   ) {
      TomeConfinementRules.WallHit best = null;

      for (TomeConfinementRules.Segment s : segments) {
         if (s.standing()) {
            double share = crossing2D(px, pz, qx, qz, s.ax, s.az, s.bx, s.bz);
            if (share < 0.0 && padRadius > 0.0) {
               TomeConfinementRules.Side a = sideOf(s, px, pz);
               TomeConfinementRules.Side b = sideOf(s, qx, qz);
               double denom = a.d() - b.d();
               if (Math.abs(denom) > 1.0E-9) {
                  double t = a.d() / denom;
                  if (t >= 0.0 && t <= 1.0) {
                     double u = a.u() + (b.u() - a.u()) * t;
                     if (u >= -padRadius && u <= s.length + padRadius) {
                        share = t;
                     }
                  }
               }
            }

            if (!(share < 0.0)) {
               double hy = py + (qy - py) * share;
               if (!(hy < s.ay - padRadius - 1.0E-9) && !(hy > s.ay + s.height + padRadius + 1.0E-9) && (best == null || share < best.share())) {
                  double hx = px + (qx - px) * share;
                  double hz = pz + (qz - pz) * share;
                  best = new TomeConfinementRules.WallHit(s, share, hx, hy, hz);
               }
            }
         }
      }

      return best;
   }

   public static void seatSegmentOnTerrain(TomeConfinementRules.Segment seg, double centerY, double maxDrop, TomeConfinementRules.WorldProbe world) {
      double fa = world.floorAt(seg.ax, seg.az, centerY);
      double fm = world.floorAt(seg.midX(), seg.midZ(), centerY);
      double fb = world.floorAt(seg.bx, seg.bz, centerY);
      if (Double.isFinite(fa) && Double.isFinite(fm) && Double.isFinite(fb)) {
         double minF = Math.min(fa, Math.min(fm, fb));
         double maxF = Math.max(fa, Math.max(fm, fb));
         if (!(minF < centerY - maxDrop - 1.0E-9) && !(maxF > centerY + maxDrop + 1.0E-9)) {
            if (!(maxF - minF > maxDrop + 1.0E-9)) {
               seg.ay = maxF;
               seg.by = maxF;
            }
         }
      }
   }

   public static boolean hurtSegment(TomeConfinementRules.Segment s, double amount, long nowTick) {
      if (s.standing() && !(amount <= 0.0)) {
         s.health = Math.max(0.0, s.health - amount);
         s.hitTick = nowTick;
         s.hitLost = amount;
         if (s.health <= 1.0E-9) {
            s.state = TomeConfinementRules.SegmentState.BROKEN;
            s.brokenTick = nowTick;
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static long initialHoldEnd(long riseEndTick, boolean casterInside, TomePowerConfig.ConfinementSpec spec) {
      return riseEndTick + (casterInside ? spec.hold() : spec.holdOutside());
   }

   public static long shortenIfOutside(long nowTick, long currentHoldEnd, long riseEndTick, boolean casterInside, TomePowerConfig.ConfinementSpec spec) {
      long shortEnd = riseEndTick + spec.holdOutside();
      return !casterInside && currentHoldEnd > shortEnd ? Math.max(nowTick, shortEnd) : currentHoldEnd;
   }

   public static TomeConfinementRules.BossAimPlan bossAim(
      TomePowerConfig.ConfinementSpec spec, double wx, double wy, double wz, List<TomeConfinementRules.AimCandidate> foes
   ) {
      if (foes.isEmpty()) {
         return new TomeConfinementRules.BossAimPlan(wx, wy, wz, null, "none");
      } else if (foes.size() == 1) {
         TomeConfinementRules.AimCandidate p = foes.getFirst();
         double d = Math.hypot(p.x() - wx, p.z() - wz);
         if (d <= spec.radius() * 1.45) {
            return new TomeConfinementRules.BossAimPlan((wx + p.x()) * 0.5, p.y(), (wz + p.z()) * 0.5, null, "solo_duel");
         } else {
            double k = d < 1.0E-9 ? 0.0 : Math.max(0.0, (d - 2.5) / d);
            return new TomeConfinementRules.BossAimPlan(wx + (p.x() - wx) * k, p.y(), wz + (p.z() - wz) * k, null, "solo_step_in");
         }
      } else {
         TomeConfinementRules.AimCandidate top = foes.getFirst();
         double topDist = Math.hypot(top.x() - wx, top.z() - wz);

         for (int i = 1; i < foes.size(); i++) {
            TomeConfinementRules.AimCandidate c = foes.get(i);
            double cd = Math.hypot(c.x() - wx, c.z() - wz);
            if (c.threat() > top.threat() + 1.0E-9 || Math.abs(c.threat() - top.threat()) <= 1.0E-9 && cd < topDist) {
               top = c;
               topDist = cd;
            }
         }

         return new TomeConfinementRules.BossAimPlan(top.x(), top.y(), top.z(), top.id(), "isolate_top_threat");
      }
   }

   public static double[] clampRange(double cx, double cz, double ax, double az, double range) {
      double dx = ax - cx;
      double dz = az - cz;
      double d = Math.hypot(dx, dz);
      return !(d <= range) && !(d < 1.0E-9) ? new double[]{cx + dx * (range / d), cz + dz * (range / d)} : new double[]{ax, az};
   }

   private static double crossing2D(double px, double pz, double qx, double qz, double ax, double az, double bx, double bz) {
      double rx = qx - px;
      double rz = qz - pz;
      double sx = bx - ax;
      double sz = bz - az;
      double den = rx * sz - rz * sx;
      if (Math.abs(den) < 1.0E-9) {
         return -1.0;
      } else {
         double dx = ax - px;
         double dz = az - pz;
         double t = (dx * sz - dz * sx) / den;
         double u = (dx * rz - dz * rx) / den;
         return t >= 0.0 && t <= 1.0 && u >= 0.0 && u <= 1.0 ? t : -1.0;
      }
   }

   public record AimCandidate(UUID id, double x, double y, double z, double threat) {
   }

   public record Body(UUID id, double x, double y, double z, double radius, double height) {
   }

   public record BossAimPlan(double x, double y, double z, @Nullable UUID targetBody, String mode) {
   }

   public static enum GapReason {
      NONE,
      TERRAIN,
      DROP,
      BODY;
   }

   public record Nudge(UUID id, double toX, double toY, double toZ) {
   }

   public record RiseOutcome(boolean up, TomeConfinementRules.GapReason why, List<TomeConfinementRules.Nudge> nudges) {
   }

   public static final class Segment {
      public final int index;
      public final double ax;
      public final double az;
      public double ay;
      public final double bx;
      public final double bz;
      public double by;
      public final double height;
      public final double length;
      public final double ux;
      public final double uz;
      public final double nx;
      public final double nz;
      public final double maxHealth;
      public double health;
      public TomeConfinementRules.SegmentState state = TomeConfinementRules.SegmentState.PENDING;
      public TomeConfinementRules.GapReason gapReason = TomeConfinementRules.GapReason.NONE;
      public long hitTick = Long.MIN_VALUE;
      public double hitLost;
      public long brokenTick = Long.MIN_VALUE;

      public Segment(
         int index,
         double ax,
         double ay,
         double az,
         double bx,
         double by,
         double bz,
         double height,
         double length,
         double ux,
         double uz,
         double nx,
         double nz,
         double maxHealth
      ) {
         this.index = index;
         this.ax = ax;
         this.ay = ay;
         this.az = az;
         this.bx = bx;
         this.by = by;
         this.bz = bz;
         this.height = height;
         this.length = length;
         this.ux = ux;
         this.uz = uz;
         this.nx = nx;
         this.nz = nz;
         this.maxHealth = maxHealth;
         this.health = maxHealth;
      }

      public double midX() {
         return (this.ax + this.bx) * 0.5;
      }

      public double midZ() {
         return (this.az + this.bz) * 0.5;
      }

      public boolean standing() {
         return this.state == TomeConfinementRules.SegmentState.UP;
      }
   }

   public static enum SegmentState {
      PENDING,
      UP,
      GAP,
      BROKEN;
   }

   public record Side(double d, double u) {
   }

   public record WallHit(TomeConfinementRules.Segment segment, double share, double hitX, double hitY, double hitZ) {
   }

   public interface WorldProbe {
      boolean solidColumn(double var1, double var3, double var5, double var7, double var9);

      double floorAt(double var1, double var3, double var5);
   }
}
