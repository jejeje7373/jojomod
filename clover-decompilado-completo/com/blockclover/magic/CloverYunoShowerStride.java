package com.blockclover.magic;

import java.util.HashMap;
import java.util.Map;
import java.util.function.DoubleFunction;

public final class CloverYunoShowerStride {
   public static final String TAKE = "mv_yuno_wind_blades_shower_007";
   public static final String PLANTS = "mv_yuno_wind_blades_shower_007/terrain_plants";
   public static final int PLANT_TICKS = 5;
   private static final String[] DIRECTIONS = new String[]{"f_0", "f_r_45", "f_r_90", "b_r_45", "b_180", "b_l_45", "f_l_90", "f_l_45"};
   private static final double[] THIGH = new double[]{0.0, -6.0, 0.0};
   private static final double[] FORWARD = new double[]{0.0, 0.0, -1.0};
   private static final double[] UP = new double[]{0.0, 1.0, 0.0};
   private static final double REACH = 11.999;

   private CloverYunoShowerStride() {
   }

   public static CloverYunoShowerStride.Stride stride(CloverYunoShowerStride.Stage stage, double tick, double castWeight) {
      double spell = smooth((tick - 10.0) / 9.0) * smooth((83.0 - tick) / 10.0) * castWeight;
      double interval = 1.0 + 2.0 * spell;
      CloverYunoShowerStride.Feet pos = stage.at(tick);
      CloverYunoShowerStride.Feet prev = stage.at(tick - interval);
      double[] local = turn((pos.x - prev.x) / interval, (pos.z - prev.z) / interval, -pos.yaw);
      double speed = Math.hypot(local[0], local[2]);
      int direction = Math.floorMod((int)Math.round(Math.atan2(local[0], -local[2]) / (Math.PI / 4)), 8);
      return new CloverYunoShowerStride.Stride("ue_melee_s2_" + (speed > 0.23 ? "run_" : "walk_") + DIRECTIONS[direction] + "_loop_ip", speed, spell);
   }

   public static void apply(
      CloverUnrealMove.Pose pose,
      DoubleFunction<CloverUnrealMove.Pose> timeline,
      CloverYunoShowerStride.Stage stage,
      double tick,
      double gaitTick,
      double castWeight
   ) {
      CloverYunoShowerStride.Stride stride = stride(stage, tick, castWeight);
      double speed = stride.speed();
      double spell = stride.spell();
      if (!(speed < 0.001)) {
         CloverYunoShowerStride.Feet pos = stage.at(tick);
         CloverUnrealMove.Pose gait = CloverUnrealMove.loopedPose(stride.clip(), Math.max(0.0, gaitTick) / 20.0);
         double weight = Math.min(1.0, speed / (0.09 + 0.045 * spell));
         if (spell == 0.0) {
            pose.walkingLegs(gait, weight);
         } else {
            Map<Double, CloverYunoShowerStride.Stance> samples = new HashMap<>();
            CloverYunoShowerStride.Stance cast = CloverYunoShowerStride.Stance.of(pose);
            samples.put(tick, cast);
            DoubleFunction<CloverYunoShowerStride.Stance> body = k -> samples.computeIfAbsent(k, t -> CloverYunoShowerStride.Stance.of(timeline.apply(t)));

            for (int i = 0; i < 2; i++) {
               boolean right = i == 0;
               double cycle = 10.0;
               double phase = (gaitTick + (right ? 0 : 5)) % cycle;
               if (phase < 0.0) {
                  phase += cycle;
               }

               double start = tick - phase;
               double swing = Math.max(0.0, (phase - 5.0) / 5.0);
               double[] mark = footprint(body, stage, pos, tick, start, right);
               if (swing > 0.0) {
                  mark = CloverUnrealMove.mix(mark, footprint(body, stage, pos, tick, start + cycle, right), smooth(swing));
               }

               double floor = stage.floor(mark[0], mark[2]);
               double[] target = turn(mark[0], mark[2], -pos.yaw);
               CloverYunoShowerStride.Leg walk = CloverYunoShowerStride.Leg.of(gait, right);
               double lift = Math.sin(Math.PI * swing);
               CloverYunoShowerStride.Solved fitted = solve(right ? cast.right : cast.left, walk, target, floor + 2.5 * lift * lift, right);
               double[] knee = gait.bone(right ? "bipedRightShin" : "bipedLeftShin").localQ();
               pose.applyLeg(right, CloverUnrealMove.slerp(walk.upper, fitted.upper, spell), CloverUnrealMove.slerp(knee, fitted.shin, spell), weight);
            }
         }
      }
   }

   private static double[] footprint(
      DoubleFunction<CloverYunoShowerStride.Stance> body,
      CloverYunoShowerStride.Stage stage,
      CloverYunoShowerStride.Feet pos,
      double tick,
      double start,
      boolean right
   ) {
      double known = Math.min(start, tick);
      CloverYunoShowerStride.Feet place = stage.at(known);
      CloverYunoShowerStride.Feet last = stage.at(known - 1.0);
      CloverYunoShowerStride.Stance model = body.apply(start);
      double[] stance = (right ? model.right : model.left).toe;
      double[] boot = turn(0.82 * stance[0], 0.82 * stance[2], place.yaw);
      double vx = place.x - last.x;
      double vz = place.z - last.z;
      double speed = Math.hypot(vx, vz);
      if (speed > 0.001) {
         double[] normal = new double[]{vz / speed, 0.0, -vx / speed};
         double handed = CloverUnrealMove.dot(normal, turn(1.0, 0.5, stage.at(0.0).yaw)) < 0.0 ? -1.0 : 1.0;
         double[] span = CloverUnrealMove.sum(model.right.toe, model.left.toe, -1.0);
         double gap = handed * 0.82 * CloverUnrealMove.dot(turn(span[0], span[2], place.yaw), normal);
         double widen = handed * (right ? 1 : -1) * Math.max(0.0, (6.0 - gap) / 2.0);
         boot = CloverUnrealMove.sum(boot, normal, widen);
      }

      double pixels = 16.0 / stage.modelScale();
      double ahead = start - known + 2.5;
      boot[0] += pixels * (place.x + vx * ahead - pos.x);
      boot[2] += pixels * (place.z + vz * ahead - pos.z);
      return boot;
   }

   private static CloverYunoShowerStride.Solved solve(
      CloverYunoShowerStride.Leg cast, CloverYunoShowerStride.Leg walk, double[] target, double clearance, boolean right
   ) {
      double[] seed = CloverUnrealMove.slerp(walk.upper, cast.upper, 0.8);
      double[] foot = CloverUnrealMove.slerp(walk.lower, cast.lower, 0.85);
      double[] pole = CloverUnrealMove.rotate(seed, FORWARD);
      double[] upperAxis = CloverUnrealMove.rotate(seed, THIGH);
      double[] lowerAxis = CloverUnrealMove.rotate(foot, THIGH);
      double dx = target[0] - cast.hip[0];
      double dz = target[2] - cast.hip[2];
      double distance = Math.hypot(dx, dz);
      double low = clearance - 0.5;
      double high = clearance + 4.0;
      double[] upper = seed;
      double[] boot = foot;

      for (int i = 0; i < 9; i++) {
         double y = (low + high) / 2.0;
         double dy = Math.clamp(y - cast.hip[1], -11.999, 11.999);
         double scale = Math.min(1.0, Math.sqrt(143.97600100000002 - dy * dy) / Math.max(distance, 1.0E-6));
         double[] to = new double[]{dx * scale, dy, dz * scale};
         double[] axis = CloverUnrealMove.unit(to);
         double[] hint = CloverUnrealMove.sum(pole, axis, -CloverUnrealMove.dot(pole, axis));
         double[] outward = CloverUnrealMove.unit(
            CloverUnrealMove.dot(hint, hint) < 0.0025 ? CloverUnrealMove.sum(FORWARD, axis, -CloverUnrealMove.dot(FORWARD, axis)) : hint
         );
         double[] knee = CloverUnrealMove.sum(CloverUnrealMove.scale(to, 0.5), outward, Math.sqrt(Math.max(0.0, 36.0 - CloverUnrealMove.dot(to, to) / 4.0)));
         upper = CloverUnrealMove.multiply(CloverUnrealMove.between(upperAxis, knee), seed);
         boot = CloverUnrealMove.multiply(CloverUnrealMove.between(lowerAxis, CloverUnrealMove.sum(to, knee, -1.0)), foot);
         double height = cast.hip[1] + knee[1] + bootBottom(boot, right);
         if (Math.abs(height - clearance) < 0.008) {
            break;
         }

         if (height < clearance) {
            low = y;
         } else {
            high = y;
         }
      }

      return new CloverYunoShowerStride.Solved(upper, CloverUnrealMove.multiply(CloverUnrealMove.conj(upper), boot));
   }

   private static double bootBottom(double[] q, boolean right) {
      double[] up = CloverUnrealMove.rotate(CloverUnrealMove.conj(q), UP);
      double radius = right ? 2.24 : 2.28;
      return Math.min(
         -(4.0 + radius) * up[1] - radius * (Math.abs(up[0]) + Math.abs(up[2])),
         Math.min((right ? -1.77 : -1.98) * up[0], (right ? 1.98 : 1.77) * up[0]) - 6.017931 * up[1] - 3.085317 * up[2]
      );
   }

   private static double[] turn(double x, double z, double yaw) {
      double c = Math.cos(yaw);
      double s = Math.sin(yaw);
      return new double[]{x * c + z * s, 0.0, z * c - x * s};
   }

   private static double smooth(double x) {
      double u = Math.clamp(x, 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   public record Feet(double x, double z, double yaw) {
   }

   private record Leg(double[] hip, double[] upper, double[] lower, double[] toe) {
      static CloverYunoShowerStride.Leg of(CloverUnrealMove.Pose pose, boolean right) {
         String side = right ? "bipedRight" : "bipedLeft";
         CloverUnrealMove.Bone upper = pose.bone(side + "Leg");
         CloverUnrealMove.Bone shin = pose.bone(side + "Shin");
         return new CloverYunoShowerStride.Leg(
            upper.p(), upper.q(), shin.q(), CloverUnrealMove.sum(shin.p(), CloverUnrealMove.rotate(shin.q(), CloverYunoShowerStride.THIGH), 1.0)
         );
      }
   }

   private record Solved(double[] upper, double[] shin) {
   }

   public interface Stage {
      CloverYunoShowerStride.Feet at(double var1);

      default double floor(double dx, double dz) {
         return 0.0;
      }

      default double modelScale() {
         return 1.0;
      }
   }

   private record Stance(CloverYunoShowerStride.Leg right, CloverYunoShowerStride.Leg left) {
      static CloverYunoShowerStride.Stance of(CloverUnrealMove.Pose pose) {
         return new CloverYunoShowerStride.Stance(CloverYunoShowerStride.Leg.of(pose, true), CloverYunoShowerStride.Leg.of(pose, false));
      }
   }

   public record Stride(String clip, double speed, double spell) {
   }
}
