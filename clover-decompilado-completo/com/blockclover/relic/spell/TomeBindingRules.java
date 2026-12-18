package com.blockclover.relic.spell;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class TomeBindingRules {
   public static final String MOVE = "tome_binding";
   private static final double EPS = 1.0E-9;

   private TomeBindingRules() {
   }

   public static List<TomeBindingRules.LockedChain> selectTargets(
      TomePowerConfig.BindingSpec spec, double ax, double ay, double az, List<TomeBindingRules.Target> candidates
   ) {
      record Scored(TomeBindingRules.Target t, double dist) {
      }

      List<Scored> inRing = new ArrayList<>();

      for (TomeBindingRules.Target t : candidates) {
         if (t.alive() && !t.ally() && !t.alreadyBound() && !t.bindImmune()) {
            double d = Math.hypot(t.x() - ax, t.z() - az);
            if (d <= spec.radius() + 1.0E-9) {
               inRing.add(new Scored(t, d));
            }
         }
      }

      inRing.sort(Comparator.comparingDouble(Scored::dist).thenComparing(sx -> sx.t().id()));
      int cap = Math.min(spec.maxChains(), inRing.size());
      List<TomeBindingRules.LockedChain> out = new ArrayList<>(cap);

      for (int i = 0; i < cap; i++) {
         Scored s = inRing.get(i);
         out.add(new TomeBindingRules.LockedChain(i, s.t().id(), ax, ay, az, s.t().x(), s.t().y(), s.t().z(), s.dist()));
      }

      return List.copyOf(out);
   }

   public static long arriveTick(long launchTick, double distance, TomePowerConfig.BindingSpec spec) {
      int flight = Math.max(spec.chainMinFlight(), (int)Math.ceil(distance / spec.chainSpeed() - 1.0E-6));
      return launchTick + flight;
   }

   public static boolean caughtOnArrival(double ax, double az, double toX, double toZ, double curX, double curZ, double missOff) {
      double dx = toX - ax;
      double dz = toZ - az;
      double l2 = dx * dx + dz * dz;
      double u = l2 < 1.0E-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((curX - ax) * dx + (curZ - az) * dz) / l2));
      double dist = Math.hypot(curX - (ax + dx * u), curZ - (az + dz * u));
      return dist < missOff - 1.0E-9;
   }

   public static boolean canHold(boolean unbindableBoss, boolean armoured, boolean alreadyBound, boolean bindImmune) {
      return !unbindableBoss && !armoured && !alreadyBound && !bindImmune;
   }

   public static double[] dragGoal(double ax, double az, double catchX, double catchZ, double dragTo) {
      double dx = catchX - ax;
      double dz = catchZ - az;
      double d = Math.hypot(dx, dz);
      return !(d <= dragTo + 1.0E-9) && !(d < 1.0E-9) ? new double[]{ax + dx * (dragTo / d), az + dz * (dragTo / d)} : new double[]{catchX, catchZ};
   }

   public static TomeBindingRules.DragStep stepDrag(
      double curX,
      double curY,
      double curZ,
      double startX,
      double startZ,
      double goalX,
      double goalZ,
      int stepIndex,
      int totalSteps,
      double bodyRadius,
      double bodyHeight,
      double maxDrop,
      TomeBindingRules.DragWorld world
   ) {
      double k = Math.min(1.0, Math.max(0.0, (double)stepIndex / Math.max(1, totalSteps)));
      double targetX = startX + (goalX - startX) * k;
      double targetZ = startZ + (goalZ - startZ) * k;
      double span = Math.hypot(targetX - curX, targetZ - curZ);
      int sub = Math.max(1, (int)Math.ceil(span / 0.25));
      double px = curX;
      double py = curY;
      double pz = curZ;
      int i = 1;

      while (i <= sub) {
         double u = (double)i / sub;
         double nx = curX + (targetX - curX) * u;
         double nz = curZ + (targetZ - curZ) * u;
         if (world.blockedByWall(px, pz, nx, nz, py, py + bodyHeight)) {
            return new TomeBindingRules.DragStep(px, py, pz, TomeBindingRules.DragStopReason.WALL);
         }

         double ny = world.floorAt(nx, nz, py);
         if (ny != Double.POSITIVE_INFINITY && !(ny > py + maxDrop + 1.0E-9)) {
            if (Double.isFinite(ny) && !(ny < py - maxDrop - 1.0E-9)) {
               if (world.inWater(nx, nz, ny)) {
                  return new TomeBindingRules.DragStep(px, py, pz, TomeBindingRules.DragStopReason.WATER);
               }

               if (world.solidColumn(nx, nz, bodyRadius, ny, ny + bodyHeight)) {
                  return new TomeBindingRules.DragStep(px, py, pz, TomeBindingRules.DragStopReason.TERRAIN);
               }

               px = nx;
               py = ny;
               pz = nz;
               i++;
               continue;
            }

            return new TomeBindingRules.DragStep(px, py, pz, TomeBindingRules.DragStopReason.DROP);
         }

         return new TomeBindingRules.DragStep(px, py, pz, TomeBindingRules.DragStopReason.TERRAIN);
      }

      return new TomeBindingRules.DragStep(
         px, py, pz, stepIndex >= totalSteps ? TomeBindingRules.DragStopReason.ARRIVED : TomeBindingRules.DragStopReason.MOVING
      );
   }

   public static TomeBindingRules.BossAimPlan bossAim(TomePowerConfig.BindingSpec spec, double wx, double wy, double wz, List<TomeBindingRules.Target> foes) {
      List<TomeBindingRules.Target> aliveFoes = foes.stream().filter(t -> t.alive() && !t.ally()).toList();
      if (aliveFoes.isEmpty()) {
         return new TomeBindingRules.BossAimPlan(wx, wy, wz, "feet_anchor");
      } else {
         for (TomeBindingRules.Target f : aliveFoes) {
            if (Math.hypot(f.x() - wx, f.z() - wz) <= spec.radius() + 1.0E-9) {
               return new TomeBindingRules.BossAimPlan(wx, wy, wz, "feet_anchor");
            }
         }

         TomeBindingRules.Target best = aliveFoes.getFirst();
         int bestCount = -1;

         for (TomeBindingRules.Target c : aliveFoes) {
            int cnt = 0;

            for (TomeBindingRules.Target o : aliveFoes) {
               if (Math.hypot(o.x() - c.x(), o.z() - c.z()) <= spec.radius() + 1.0E-9) {
                  cnt++;
               }
            }

            if (cnt > bestCount) {
               bestCount = cnt;
               best = c;
            }
         }

         double sx = 0.0;
         double sy = 0.0;
         double sz = 0.0;
         int members = 0;

         for (TomeBindingRules.Target ox : aliveFoes) {
            if (Math.hypot(ox.x() - best.x(), ox.z() - best.z()) <= spec.radius() + 1.0E-9) {
               sx += ox.x();
               sy += ox.y();
               sz += ox.z();
               members++;
            }
         }

         double cx = members > 0 ? sx / members : best.x();
         double cy = members > 0 ? sy / members : best.y();
         double cz = members > 0 ? sz / members : best.z();
         double d = Math.hypot(cx - wx, cz - wz);
         if (d > spec.range()) {
            cx = wx + (cx - wx) * spec.range() / d;
            cz = wz + (cz - wz) * spec.range() / d;
         }

         return new TomeBindingRules.BossAimPlan(cx, cy, cz, "cluster_anchor");
      }
   }

   public record BossAimPlan(double x, double y, double z, String mode) {
   }

   public record DragStep(double x, double y, double z, TomeBindingRules.DragStopReason reason) {
      public boolean ended() {
         return this.reason != TomeBindingRules.DragStopReason.MOVING;
      }
   }

   public static enum DragStopReason {
      MOVING,
      ARRIVED,
      TERRAIN,
      WALL,
      DROP,
      WATER;
   }

   public interface DragWorld {
      boolean solidColumn(double var1, double var3, double var5, double var7, double var9);

      double floorAt(double var1, double var3, double var5);

      boolean inWater(double var1, double var3, double var5);

      boolean blockedByWall(double var1, double var3, double var5, double var7, double var9, double var11);
   }

   public record LockedChain(
      int index, UUID targetId, double anchorX, double anchorY, double anchorZ, double lockedX, double lockedY, double lockedZ, double distance
   ) {
   }

   public record Target(
      UUID id, double x, double y, double z, boolean alive, boolean ally, boolean alreadyBound, boolean bindImmune, boolean unbindableBoss, boolean armoured
   ) {
   }
}
