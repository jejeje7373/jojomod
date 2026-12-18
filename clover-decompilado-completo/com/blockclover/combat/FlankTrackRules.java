package com.blockclover.combat;

import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class FlankTrackRules {
   public static final FlankTrackRules.World OPEN_WORLD = new FlankTrackRules.World() {
      @Override
      public Double ground(double x, double y, double z) {
         return 0.0;
      }

      @Override
      public double clearTo(Vec3 a, Vec3 b) {
         return 1.0;
      }

      @Override
      public boolean allowed(Vec3 point) {
         return true;
      }
   };
   public static final int VELOCITY_TICKS = 3;

   private FlankTrackRules() {
   }

   private static double flat(Vec3 v) {
      return Math.hypot(v.x, v.z);
   }

   private static double clamp(double v, double lo, double hi) {
      return Math.max(lo, Math.min(hi, v));
   }

   private static double smooth(double u) {
      return u * u * (3.0 - 2.0 * u);
   }

   @Nullable
   public static <T> FlankTrackRules.Candidate<T> lockTarget(
      FlankTrackRules.Track track, Vec3 eye, Vec3 look, Vec3 feet, List<FlankTrackRules.Candidate<T>> candidates, FlankTrackRules.World world, int side
   ) {
      double ln = look.length();
      if (!(ln > 1.0E-9)) {
         return null;
      } else {
         Vec3 dir = look.scale(1.0 / ln);
         FlankTrackRules.Candidate<T> best = null;
         double bestMiss = Double.POSITIVE_INFINITY;
         double bestDist = Double.POSITIVE_INFINITY;

         for (FlankTrackRules.Candidate<T> t : candidates) {
            if (t.visible()) {
               Vec3 to = t.pos().subtract(feet);
               double d = flat(to);
               if (d > 0.0 && d <= track.range() && !(Math.abs(to.y) > track.heightBand())) {
                  Vec3 mid = new Vec3(t.pos().x - eye.x, t.pos().y + 0.9 - eye.y, t.pos().z - eye.z);
                  double along = mid.dot(dir);
                  if (!(along <= 0.0)) {
                     Vec3 off = mid.subtract(dir.scale(along));
                     double miss = off.length();
                     if (!(miss > track.aimAssist())
                        && world.allowed(t.pos())
                        && !(world.lineClear(eye, new Vec3(t.pos().x, t.pos().y + 0.9, t.pos().z)) < 1.0)
                        && landingPoint(track, feet, t.pos(), side, world, true, feet) != null
                        && (miss < bestMiss - 1.0E-6 || Math.abs(miss - bestMiss) <= 1.0E-6 && d < bestDist)) {
                        best = t;
                        bestMiss = miss;
                        bestDist = d;
                     }
                  }
               }
            }
         }

         return best;
      }
   }

   public static Vec3 predicted(FlankTrackRules.Track track, Vec3 pos, Vec3 velocity, double ticksLeft) {
      double shift = Math.min(track.leadCap(), flat(velocity) * Math.max(0.0, ticksLeft) * track.lead());
      double vn = flat(velocity);
      return !(vn < 1.0E-6) && !(shift <= 0.0) ? new Vec3(pos.x + velocity.x / vn * shift, pos.y, pos.z + velocity.z / vn * shift) : pos;
   }

   @Nullable
   public static FlankTrackRules.Landing landingPoint(
      FlankTrackRules.Track track, Vec3 origin, Vec3 at, int side, FlankTrackRules.World world, boolean allowFlip, Vec3 fromPos
   ) {
      Vec3 to = at.subtract(origin);
      double d = flat(to);
      if (d < 1.0E-9) {
         d = 1.0;
      }

      double fx = to.x / d;
      double fz = to.z / d;
      double rx = -fz;
      double rz = fx;
      int[] sides = allowFlip ? new int[]{side, -side} : new int[]{side};

      for (int s : sides) {
         double px = at.x + rx * s * track.offset() + fx * track.behind();
         double pz = at.z + rz * s * track.offset() + fz * track.behind();
         Double y = world.ground(px, at.y, pz);
         if (y != null) {
            Vec3 p = new Vec3(px, y, pz);
            if (world.allowed(p) && world.clearTo(origin, p) >= 1.0 && world.clearTo(fromPos, p) >= 1.0) {
               return new FlankTrackRules.Landing(p, s, s == side ? FlankTrackRules.Mode.FLANK : FlankTrackRules.Mode.OTHER);
            }
         }
      }

      double reach = world.clearTo(origin, at) * d;
      double stop = Math.min(reach - track.stopShort(), d - track.offset());
      if (stop <= 0.0) {
         return null;
      } else {
         double px = origin.x + fx * stop;
         double pz = origin.z + fz * stop;
         Double y = world.ground(px, origin.y, pz);
         if (y == null) {
            return null;
         } else {
            Vec3 landed = new Vec3(px, y, pz);
            return world.allowed(landed) && !(world.clearTo(fromPos, landed) < 1.0)
               ? new FlankTrackRules.Landing(landed, side, FlankTrackRules.Mode.SHORT)
               : null;
         }
      }
   }

   public static double progress(FlankTrackRules.Track track, double tick) {
      return smooth(clamp((tick - track.launch()) / (track.arrival() - track.launch()), 0.0, 1.0));
   }

   public record Candidate<T>(T value, Vec3 pos, boolean visible) {
      public Candidate(T value, Vec3 pos) {
         this(value, pos, true);
      }
   }

   public static final class FlankDash {
      private final FlankTrackRules.Track track;
      private final Vec3 origin;
      private final int preferredSide;
      private final FlankTrackRules.World world;
      private int committedSide;
      private final ArrayDeque<Vec3> recent = new ArrayDeque<>(4);
      private Vec3 faceTo;
      private Vec3 velocity = Vec3.ZERO;
      @Nullable
      private FlankTrackRules.Landing landing;
      private double tick;
      private boolean broken;
      private boolean dodged;
      private final boolean speedBreak;

      public FlankDash(FlankTrackRules.Track track, Vec3 origin, Vec3 targetPos, int side, FlankTrackRules.World world) {
         this(track, origin, targetPos, side, world, true);
      }

      public FlankDash(FlankTrackRules.Track track, Vec3 origin, Vec3 targetPos, int side, FlankTrackRules.World world, boolean speedBreak) {
         this.speedBreak = speedBreak;
         this.track = track;
         this.origin = origin;
         this.preferredSide = side < 0 ? -1 : 1;
         this.committedSide = this.preferredSide;
         this.world = world;
         this.recent.add(targetPos);
         this.faceTo = targetPos;
         this.aimAt(targetPos, track.hitTick(), true, origin);
         if (this.landing != null) {
            this.committedSide = this.landing.side();
         }
      }

      @Nullable
      public FlankTrackRules.Landing landing() {
         return this.landing;
      }

      public Vec3 faceTo() {
         return this.faceTo;
      }

      public int committedSide() {
         return this.committedSide;
      }

      public boolean broken() {
         return this.broken;
      }

      public boolean dodged() {
         return this.dodged;
      }

      public int homingEnd() {
         return this.track.homingEnd();
      }

      private void aimAt(Vec3 pos, double ticksLeft, boolean allowFlip, Vec3 fromPos) {
         int useSide = allowFlip ? this.preferredSide : this.committedSide;
         Vec3 pred = FlankTrackRules.predicted(this.track, pos, this.velocity, ticksLeft);
         FlankTrackRules.Landing next = FlankTrackRules.landingPoint(this.track, this.origin, pred, useSide, this.world, allowFlip, fromPos);
         if (next == null) {
            next = FlankTrackRules.landingPoint(this.track, this.origin, pos, useSide, this.world, allowFlip, fromPos);
         }

         if (next != null && FlankTrackRules.flat(next.point().subtract(this.origin)) <= this.track.maxTravel()) {
            this.landing = next;
            this.faceTo = next.mode() == FlankTrackRules.Mode.SHORT ? pos : pred;
            if (allowFlip) {
               this.committedSide = next.side();
            }
         }
      }

      public Vec3 step(int nextTick, Vec3 targetPos) {
         return this.step(nextTick, targetPos, false);
      }

      public Vec3 step(int nextTick, Vec3 targetPos, boolean dodgedNow) {
         Vec3 prevPos = this.position(this.tick);
         Vec3 oldest = this.recent.peekFirst();
         this.velocity = targetPos.subtract(oldest).scale(1.0 / this.recent.size());
         this.recent.addLast(targetPos);
         if (this.recent.size() > 3) {
            this.recent.removeFirst();
         }

         this.tick = nextTick;
         if (dodgedNow) {
            this.dodged = true;
         }

         if (this.dodged || this.speedBreak && FlankTrackRules.flat(this.velocity) > this.track.maxTrackStep()) {
            this.broken = true;
         }

         if (!this.broken && nextTick <= this.homingEnd()) {
            this.aimAt(targetPos, this.track.hitTick() - nextTick, false, prevPos);
         }

         return this.position(nextTick);
      }

      public Vec3 position(double atTick) {
         if (this.landing == null) {
            return this.origin;
         } else {
            double p = FlankTrackRules.progress(this.track, atTick);
            Vec3 to = this.landing.point();
            return new Vec3(this.origin.x + (to.x - this.origin.x) * p, this.origin.y + (to.y - this.origin.y) * p, this.origin.z + (to.z - this.origin.z) * p);
         }
      }

      public boolean hits(Vec3 targetPos) {
         if (this.landing != null && !this.dodged) {
            Vec3 from = this.landing.point();
            Vec3 to = targetPos.subtract(from);
            double d = FlankTrackRules.flat(to);
            if (!(d > this.track.hitReach()) && !(to.y + 1.8 < -this.track.hitBelow()) && !(to.y > this.track.hitAbove())) {
               if (d > 1.0E-6 && this.track.hitHalfAngle() < 180.0) {
                  Vec3 f = this.faceTo.subtract(from);
                  double fn = FlankTrackRules.flat(f);
                  if (fn > 1.0E-6) {
                     double cos = FlankTrackRules.clamp((to.x * f.x + to.z * f.z) / (d * fn), -1.0, 1.0);
                     if (Math.toDegrees(Math.acos(cos)) > this.track.hitHalfAngle()) {
                        return false;
                     }
                  }
               }

               Vec3 eye = new Vec3(from.x, from.y + 1.2, from.z);
               Vec3 mid = new Vec3(targetPos.x, targetPos.y + 0.9, targetPos.z);
               return this.world.lineClear(eye, mid) >= 1.0;
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   public record Landing(Vec3 point, int side, FlankTrackRules.Mode mode) {
   }

   public static enum Mode {
      FLANK,
      OTHER,
      SHORT;
   }

   public record Track(
      double range,
      double heightBand,
      double aimAssist,
      double launch,
      double arrival,
      int hitTick,
      int homingEndTicks,
      double lead,
      double leadCap,
      double maxTrackStep,
      double offset,
      double behind,
      double hitReach,
      double hitHalfAngle,
      double hitBelow,
      double hitAbove,
      double stopShort,
      double maxTravel
   ) {
      public static final FlankTrackRules.Track DEFAULT = new FlankTrackRules.Track(
         11.0, 3.0, 1.5, 4.3333, 11.3333, 12, 3, 0.75, 1.4, 0.4, 1.45, 0.0, 2.05, 65.0, 0.5, 3.2, 0.4, 15.0
      );

      public int homingEnd() {
         return this.hitTick - this.homingEndTicks;
      }
   }

   public interface World {
      @Nullable
      Double ground(double var1, double var3, double var5);

      double clearTo(Vec3 var1, Vec3 var2);

      default double lineClear(Vec3 from, Vec3 to) {
         return this.clearTo(from, to);
      }

      boolean allowed(Vec3 var1);
   }
}
