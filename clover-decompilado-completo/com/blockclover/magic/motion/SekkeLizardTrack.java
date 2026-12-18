package com.blockclover.magic.motion;

import com.blockclover.magic.CloverSekkeKit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class SekkeLizardTrack {
   public static final int RUN_START = 28;
   public static final double STOP_DISTANCE = 1.15;
   public static final double MIN_STEP = 0.24;
   public static final double MAX_STEP = 0.8;
   public static final double MAX_LEAP_REACH = 3.6;
   public static final double LEAP_CONE_DEGREES = 65.0;
   public static final double LEAP_ARC_HEIGHT = 0.38;
   public static final double BURST_RADIUS = 1.45;
   public static final double BURST_MIN_Y = -0.9;
   public static final double BURST_MAX_Y = 2.1;
   public static final double ACQUIRE_RADIUS = 2.4;
   public static final double CORRIDOR_RADIUS = 2.0;
   public static final double REACQUIRE_RANGE = 5.5;
   public static final double REACQUIRE_COS = Math.cos(Math.toRadians(100.0));
   public static final double STEP_UP_MAX = 1.05;
   public static final double STEP_DOWN_MAX = 1.65;
   public static final double CLOSE_HOP_THRESHOLD = 2.65;
   public static final double MIN_HOP_DISTANCE = 0.35;
   public static final double LEAD_TICKS = 3.0;
   public static final double MAX_LEAD = 1.35;
   public static final double MAX_OBSERVED_SPEED = 0.38;
   public static final int OBSERVED_WINDOW = 3;
   private static final double[] CORNER_DETOUR_ANGLES = new double[]{30.0, -30.0, 60.0, -60.0, 92.0, -92.0};
   private static final double EPS = 1.0E-8;

   private SekkeLizardTrack() {
   }

   public static double hopDropDistance(double authoredDrop, double preyDist) {
      return Double.isFinite(preyDist) && !(preyDist >= 2.65) ? Math.min(authoredDrop, Math.max(0.35, preyDist - 1.15)) : authoredDrop;
   }

   public static SekkeLizardTrack.State step(SekkeLizardTrack.State state, Vec3 goal, int age, int leapAge, CloverSekkeKit.Tracking tracking) {
      return step(state, goal, age, leapAge, tracking, 0.8);
   }

   public static SekkeLizardTrack.State step(SekkeLizardTrack.State state, Vec3 goal, int age, int leapAge, CloverSekkeKit.Tracking tracking, double maxStep) {
      int remaining = Math.max(1, leapAge - age);
      double dx = goal.x - state.pos.x;
      double dz = goal.z - state.pos.z;
      double dist = Math.hypot(dx, dz);
      Vec3 dir = flatUnit(state.dir);
      boolean canSteer = age < leapAge - tracking.freezeTicks();
      if (canSteer && dist > 1.0E-4) {
         dir = turnToward(dir, new Vec3(dx / dist, 0.0, dz / dist), Math.toRadians(tracking.maxTurnDegreesPerTick()));
      }

      double needed = Math.max(0.0, dist - 1.15);
      double stepCap = Math.max(0.8, maxStep);
      double stepLen = needed <= 0.08 ? 0.0 : Math.clamp(needed / remaining, Math.min(needed, 0.24), Math.min(needed, stepCap));
      Vec3 next = new Vec3(state.pos.x + dir.x * stepLen, state.pos.y, state.pos.z + dir.z * stepLen);
      return new SekkeLizardTrack.State(next, dir);
   }

   public static SekkeLizardTrack.StepResult stepWithTerrain(
      SekkeLizardTrack.State state,
      Vec3 goal,
      int age,
      int leapAge,
      CloverSekkeKit.Tracking tracking,
      double maxStep,
      @Nullable Vec3 origin,
      double maxGroundLeash,
      SekkeLizardTrack.GroundProbe probe
   ) {
      SekkeLizardTrack.State raw = step(state, goal, age, leapAge, tracking, maxStep);
      boolean canSteer = age < leapAge - tracking.freezeTicks();
      double stepLen = Math.hypot(raw.pos.x - state.pos.x, raw.pos.z - state.pos.z);
      SekkeLizardTrack.StepResult direct = tryCandidate(state, raw.pos, raw.dir, origin, maxGroundLeash, probe);
      if (direct != null) {
         return direct;
      } else {
         if (stepLen > 0.05) {
            double beforeDist = flatDist(state.pos, goal);
            Vec3 toGoal = flatUnit(new Vec3(goal.x - state.pos.x, 0.0, goal.z - state.pos.z), raw.dir);
            SekkeLizardTrack.StepResult best = null;
            double bestScore = Double.POSITIVE_INFINITY;

            for (double deg : CORNER_DETOUR_ANGLES) {
               Vec3 detourDir = rotateFlat(toGoal, Math.toRadians(deg));
               if (!(detourDir.x * toGoal.x + detourDir.z * toGoal.z < -0.05)) {
                  boolean wide = Math.abs(deg) > 45.0;
                  double slideLen = stepLen * (wide ? 0.9 : 0.96);
                  Vec3 cand = new Vec3(state.pos.x + detourDir.x * slideLen, state.pos.y, state.pos.z + detourDir.z * slideLen);
                  SekkeLizardTrack.StepResult hit = tryCandidate(state, cand, canSteer ? detourDir : raw.dir, origin, maxGroundLeash, probe);
                  if (hit != null) {
                     double afterDist = flatDist(hit.pos, goal);
                     if (wide) {
                        Vec3 toGoalAfter = flatUnit(new Vec3(goal.x - hit.pos.x, 0.0, goal.z - hit.pos.z), detourDir);
                        Vec3 pastCorner = probe.probe(hit.pos, hit.pos.x + detourDir.x * 0.75, hit.pos.z + detourDir.z * 0.75);
                        Vec3 turnsIn = pastCorner != null
                           ? probe.probe(pastCorner, pastCorner.x + toGoalAfter.x * 0.85, pastCorner.z + toGoalAfter.z * 0.85)
                           : null;
                        Vec3 turnsNow = probe.probe(hit.pos, hit.pos.x + toGoalAfter.x * 0.85, hit.pos.z + toGoalAfter.z * 0.85);
                        if (turnsNow == null && turnsIn == null || afterDist > beforeDist + 0.35) {
                           continue;
                        }
                     } else if (afterDist > beforeDist - 0.05) {
                        continue;
                     }

                     double score = afterDist + Math.abs(deg) * 0.002;
                     if (score < bestScore) {
                        bestScore = score;
                        best = hit;
                     }
                  }
               }
            }

            if (best != null) {
               return best;
            }
         }

         return new SekkeLizardTrack.StepResult(state.pos, raw.dir, true);
      }
   }

   public static Vec3 observedVel(Vec3 oldPos, Vec3 curPos, int ticks) {
      if (ticks <= 0) {
         return Vec3.ZERO;
      } else {
         double vx = (curPos.x - oldPos.x) / ticks;
         double vz = (curPos.z - oldPos.z) / ticks;
         double spd = Math.hypot(vx, vz);
         if (spd > 0.38 && spd > 1.0E-8) {
            double s = 0.38 / spd;
            vx *= s;
            vz *= s;
         }

         return new Vec3(vx, 0.0, vz);
      }
   }

   @Nullable
   private static SekkeLizardTrack.StepResult tryCandidate(
      SekkeLizardTrack.State state, Vec3 candPos, Vec3 candDir, @Nullable Vec3 origin, double maxGroundLeash, SekkeLizardTrack.GroundProbe probe
   ) {
      Vec3 clamped = clampLeash(candPos, origin, maxGroundLeash);
      if (flatDist(state.pos, clamped) <= 1.0E-5) {
         return new SekkeLizardTrack.StepResult(state.pos, candDir, false);
      } else {
         Vec3 ground = probe.probe(state.pos, clamped.x, clamped.z);
         if (ground == null) {
            return null;
         } else {
            return origin != null && Double.isFinite(maxGroundLeash) && flatDist(origin, ground) > maxGroundLeash + 0.05
               ? null
               : new SekkeLizardTrack.StepResult(ground, candDir, false);
         }
      }
   }

   private static Vec3 clampLeash(Vec3 p, @Nullable Vec3 origin, double maxGroundLeash) {
      if (origin != null && Double.isFinite(maxGroundLeash)) {
         double ox = p.x - origin.x;
         double oz = p.z - origin.z;
         double d = Math.hypot(ox, oz);
         if (d <= maxGroundLeash + 1.0E-6) {
            return p;
         } else {
            double scale = maxGroundLeash / d;
            return new Vec3(origin.x + ox * scale, p.y, origin.z + oz * scale);
         }
      } else {
         return p;
      }
   }

   public static List<Vec3> predict(SekkeLizardTrack.State start, Vec3 goal, int fromAge, int leapAge, CloverSekkeKit.Tracking tracking) {
      return predict(start, goal, fromAge, leapAge, tracking, 0.8);
   }

   public static List<Vec3> predict(SekkeLizardTrack.State start, Vec3 goal, int fromAge, int leapAge, CloverSekkeKit.Tracking tracking, double maxStep) {
      List<Vec3> path = new ArrayList<>(Math.max(1, leapAge - fromAge + 1));
      path.add(start.pos);
      SekkeLizardTrack.State current = start;

      for (int t = fromAge; t < leapAge; t++) {
         current = step(current, goal, t, leapAge, tracking, maxStep);
         path.add(current.pos);
      }

      return List.copyOf(path);
   }

   public static SekkeLizardTrack.State predictWithTerrain(
      List<Vec3> outPath,
      SekkeLizardTrack.State start,
      Vec3 goal,
      int fromAge,
      int leapAge,
      CloverSekkeKit.Tracking tracking,
      double maxStep,
      @Nullable Vec3 origin,
      double maxGroundLeash,
      SekkeLizardTrack.GroundProbe probe
   ) {
      SekkeLizardTrack.State current = new SekkeLizardTrack.State(start.pos, flatUnit(start.dir));

      for (int t = fromAge; t < leapAge; t++) {
         SekkeLizardTrack.StepResult next = stepWithTerrain(current, goal, t, leapAge, tracking, maxStep, origin, maxGroundLeash, probe);
         if (next.blocked()) {
            break;
         }

         current = new SekkeLizardTrack.State(next.pos(), next.dir());
         outPath.add(current.pos);
      }

      return current;
   }

   public static Vec3 computeLeapTip(Vec3 from, @Nullable Vec3 lockedDir, Vec3 targetChest, Vec3 targetVelocity, int leadWindowTicks) {
      double vx = targetVelocity.x;
      double vz = targetVelocity.z;
      double speed = Math.hypot(vx, vz);
      if (speed > 0.38 && speed > 1.0E-8) {
         double s = 0.38 / speed;
         vx *= s;
         vz *= s;
      }

      double leadScale = Math.min(3.0, leadWindowTicks * 0.55);
      double lx = vx * leadScale;
      double lz = vz * leadScale;
      double leadLen = Math.hypot(lx, lz);
      if (leadLen > 1.35 && leadLen > 1.0E-8) {
         double s = 1.35 / leadLen;
         lx *= s;
         lz *= s;
      }

      double ax = targetChest.x + lx;
      double ay = targetChest.y;
      double az = targetChest.z + lz;
      double hdx = ax - from.x;
      double hdz = az - from.z;
      double hdist = Math.hypot(hdx, hdz);
      if (lockedDir != null && hdist > 1.2) {
         Vec3 clampedDir = turnToward(lockedDir, new Vec3(hdx / hdist, 0.0, hdz / hdist), Math.toRadians(65.0));
         ax = from.x + clampedDir.x * hdist;
         az = from.z + clampedDir.z * hdist;
         hdx = ax - from.x;
         hdz = az - from.z;
      }

      double dy = ay - from.y;
      double len = Math.sqrt(hdx * hdx + dy * dy + hdz * hdz);
      if (len < 1.0E-6) {
         Vec3 fwd = lockedDir != null ? flatUnit(lockedDir) : new Vec3(0.0, 0.0, -1.0);
         return new Vec3(from.x + fwd.x * 0.5, from.y + 0.5, from.z + fwd.z * 0.5);
      } else {
         double scale = Math.min(3.6, len) / len;
         return new Vec3(from.x + hdx * scale, from.y + dy * scale, from.z + hdz * scale);
      }
   }

   public static Vec3 leapTip(Vec3 from, Vec3 targetChest, Vec3 targetVelocity, int leapTicks) {
      return computeLeapTip(from, null, targetChest, targetVelocity, leapTicks);
   }

   public static Vec3 leapArc(Vec3 from, Vec3 tip, double u) {
      double c = Math.clamp(u, 0.0, 1.0);
      return new Vec3(from.x + (tip.x - from.x) * c, from.y + (tip.y - from.y) * c + 1.52 * c * (1.0 - c), from.z + (tip.z - from.z) * c);
   }

   public static SekkeLizardTrack.LeapClip clipLeapAgainstTerrain(Vec3 from, Vec3 tip, int leapTicks, @Nullable SekkeLizardTrack.WallProbe hitsWall) {
      Vec3 prev = from;
      int steps = Math.max(1, leapTicks);

      for (int i = 1; i <= steps; i++) {
         Vec3 next = leapArc(from, tip, (double)i / steps);
         Vec3 segA = prev.add(0.0, 0.18, 0.0);
         Vec3 segB = next.add(0.0, 0.18, 0.0);
         if (hitsWall != null && hitsWall.blocked(segA, segB, 0.12)) {
            return new SekkeLizardTrack.LeapClip(prev, true);
         }

         prev = next;
      }

      return new SekkeLizardTrack.LeapClip(tip, false);
   }

   public static boolean burstHitsBox(Vec3 burstCenter, AABB box, double burstRadius) {
      double halfWidth = Math.max(box.getXsize(), box.getZsize()) * 0.5;
      Vec3 targetFeet = new Vec3((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
      return burstHitsBox(burstCenter, targetFeet, halfWidth, box.getYsize(), burstRadius);
   }

   public static boolean burstHitsBox(Vec3 burstCenter, Vec3 targetFeet, double targetHalfWidth, double targetHeight, double burstRadius) {
      double minY = targetFeet.y;
      double maxY = targetFeet.y + targetHeight;
      return !(minY > burstCenter.y + 2.1) && !(maxY < burstCenter.y + -0.9)
         ? flatDist(burstCenter, targetFeet) <= burstRadius + targetHalfWidth + 1.0E-6
         : false;
   }

   public static double horizontalSegmentDistSq(Vec3 p, Vec3 a, Vec3 b) {
      double abx = b.x - a.x;
      double abz = b.z - a.z;
      double lenSq = abx * abx + abz * abz;
      double t = lenSq < 1.0E-8 ? 0.0 : Math.clamp(((p.x - a.x) * abx + (p.z - a.z) * abz) / lenSq, 0.0, 1.0);
      double dx = p.x - (a.x + abx * t);
      double dz = p.z - (a.z + abz * t);
      return dx * dx + dz * dz;
   }

   public static double flatDist(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   private static Vec3 rotateFlat(Vec3 dir, double radians) {
      double c = Math.cos(radians);
      double s = Math.sin(radians);
      return flatUnit(new Vec3(dir.x * c - dir.z * s, 0.0, dir.x * s + dir.z * c), dir);
   }

   private static Vec3 turnToward(Vec3 dir, Vec3 want, double maxRadians) {
      Vec3 d = flatUnit(dir);
      Vec3 w = flatUnit(want, d);
      double dot = Math.clamp(d.x * w.x + d.z * w.z, -1.0, 1.0);
      double cross = d.x * w.z - d.z * w.x;
      double angle = Math.atan2(cross, dot);
      double turn = Math.clamp(angle, -maxRadians, maxRadians);
      return rotateFlat(d, turn);
   }

   public static Vec3 flatUnit(Vec3 v) {
      return flatUnit(v, new Vec3(0.0, 0.0, -1.0));
   }

   public static Vec3 flatUnit(Vec3 v, Vec3 fallback) {
      double len = Math.hypot(v.x, v.z);
      return len < 1.0E-8 ? new Vec3(fallback.x, 0.0, fallback.z) : new Vec3(v.x / len, 0.0, v.z / len);
   }

   @FunctionalInterface
   public interface GroundProbe {
      @Nullable
      Vec3 probe(Vec3 var1, double var2, double var4);
   }

   public record LeapClip(Vec3 tip, boolean wallBlocked) {
   }

   public record State(Vec3 pos, Vec3 dir) {
   }

   public record StepResult(Vec3 pos, Vec3 dir, boolean blocked) {
   }

   @FunctionalInterface
   public interface WallProbe {
      boolean blocked(Vec3 var1, Vec3 var2, double var3);
   }
}
