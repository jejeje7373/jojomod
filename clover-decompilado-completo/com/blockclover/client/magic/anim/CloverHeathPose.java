package com.blockclover.client.magic.anim;

import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverFpArmPlayer;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CloverHeathPose {
   private static final Map<String, double[]> SLUMP = Map.of(
      "bipedBody",
      new double[]{0.42, -0.1, 0.12},
      "bipedHead",
      new double[]{0.33, 0.09, 0.12},
      "bipedRightArm",
      new double[]{-0.18, -0.12, 0.19},
      "bipedLeftArm",
      new double[]{-0.08, 0.1, -0.24}
   );
   private static final CloverClipCore.ArmPose MAIN = new CloverClipCore.ArmPose(new double[]{8.0, 0.0, -19.0}, new double[]{-0.14, -0.04, -0.07});
   private static final CloverClipCore.ArmPose OFF = new CloverClipCore.ArmPose(new double[]{2.0, 0.0, -21.0}, new double[]{-0.14, -0.16, -0.12});
   private static final float[] HEIGHTS = ComboOneMotion.spineHeights();
   private static final int ROOT = CloverUnrealMove.BONES.indexOf("biped");
   private static final int BODY = CloverUnrealMove.BONES.indexOf("bipedBody");
   private static final int HEAD = CloverUnrealMove.BONES.indexOf("bipedHead");
   private static final int RIGHT_ARM = CloverUnrealMove.BONES.indexOf("bipedRightArm");
   private static final int LEFT_ARM = CloverUnrealMove.BONES.indexOf("bipedLeftArm");
   private static final int RIGHT_LEG = CloverUnrealMove.BONES.indexOf("bipedRightLeg");
   private static final int LEFT_LEG = CloverUnrealMove.BONES.indexOf("bipedLeftLeg");
   private static final int[] SHOULDERS = new int[]{HEAD, RIGHT_ARM, LEFT_ARM};
   private static final Quaternionf[] HANGING = new Quaternionf[]{turn(-0.3, 0.09, -0.08), turn(0.13, 0.03, 0.15), turn(0.06, -0.06, -0.14)};
   private static final Quaternionf RIGHT_ELBOW = turn(0.17, 0.0, 0.0);
   private static final Quaternionf LEFT_ELBOW = turn(0.11, 0.0, 0.0);

   private CloverHeathPose() {
   }

   private static double stun(CastStartPayload cast, double age) {
      for (CloverHeathEventPayload e : ClientHeathEffects.events(cast.entityId(), cast.startTick())) {
         if (e.event().equals("backlash")) {
            double since = age - (e.tick() - cast.startTick());
            double duration = CloverHeathGeometry.DATA.counter().stunTicks();
            return stunWeight(since, duration);
         }
      }

      return 0.0;
   }

   static double stunWeight(double since, double duration) {
      return Math.clamp(Math.min(since / 2.0, (duration - since) / 3.0), 0.0, 1.0);
   }

   static double hitPulse(double since) {
      return since >= 0.0 && since < 6.0 ? Math.sin(Math.PI * Math.sqrt(since / 6.0)) : 0.0;
   }

   private static double recoil(CastStartPayload cast, double age) {
      double recoil = 0.0;

      for (CloverHeathEventPayload e : ClientHeathEffects.events(cast.entityId(), cast.startTick())) {
         if (e.event().equals("charge")) {
            double since = age - (e.tick() - cast.startTick());
            recoil = Math.max(recoil, hitPulse(since));
         }
      }

      return recoil;
   }

   static Map<String, CloverClipCore.BonePose> body(Map<String, CloverClipCore.BonePose> base, CastStartPayload cast, double age) {
      return body(base, recoil(cast, age), stun(cast, age));
   }

   static Map<String, CloverClipCore.BonePose> body(Map<String, CloverClipCore.BonePose> base, double recoil, double weight) {
      if (recoil > 0.0) {
         base = new HashMap<>(base);
         CloverClipCore.BonePose body = base.getOrDefault("bipedBody", new CloverClipCore.BonePose(null, null, null));
         double[] r = body.rot() == null ? new double[3] : body.rot();
         base.put("bipedBody", new CloverClipCore.BonePose(new double[]{r[0] - 0.15 * recoil, r[1] + 0.055 * recoil, r[2]}, body.pos(), body.scale()));
      }

      if (weight == 0.0) {
         return base;
      } else {
         HashMap<String, CloverClipCore.BonePose> slumped = new HashMap<>(base);

         for (Entry<String, double[]> entry : SLUMP.entrySet()) {
            CloverClipCore.BonePose bone = base.getOrDefault(entry.getKey(), new CloverClipCore.BonePose(null, null, null));
            slumped.put(entry.getKey(), new CloverClipCore.BonePose(entry.getValue(), bone.pos(), bone.scale()));
         }

         return CloverClipCore.blend(base, slumped, weight * 2.0);
      }
   }

   static CloverFpArmPlayer.Arms arms(CloverFpArmPlayer.Arms base, CastStartPayload cast, double age) {
      return new CloverFpArmPlayer.Arms(arm(base.main(), cast, age, false), base.off() == null ? null : arm(base.off(), cast, age, true));
   }

   static CloverFpArmPlayer.Arms arms(CloverFpArmPlayer.Arms base, double w) {
      return w == 0.0
         ? base
         : new CloverFpArmPlayer.Arms(CloverFpArmPlayer.lerp(base.main(), MAIN, w), base.off() == null ? null : CloverFpArmPlayer.lerp(base.off(), OFF, w));
   }

   public static CloverClipCore.ArmPose arm(CloverClipCore.ArmPose base, CastStartPayload cast, double age, boolean off) {
      double hit = recoil(cast, age);
      double weight = stun(cast, age);
      if (hit != 0.0) {
         double[] r = base.rot();
         double[] p = base.pos();
         base = new CloverClipCore.ArmPose(new double[]{r[0] - 5.0 * hit, r[1], r[2] + 3.0 * hit}, new double[]{p[0], p[1] + 0.016 * hit, p[2] + 0.023 * hit});
      }

      return weight == 0.0 ? base : CloverFpArmPlayer.lerp(base, off ? OFF : MAIN, weight);
   }

   public static boolean finished(LivingEntity owner, CastStartPayload cast, double age, double end) {
      if (age > end) {
         return true;
      } else {
         CloverHeathStatus status = CloverHeathStatus.of(owner);
         double now = cast.startTick() + age;
         if (status.frozenEnd() > now) {
            return true;
         } else {
            boolean guarding = status.guarding() && age >= CloverHeathKit.page(cast.moveId()).busyTo();
            return !guarding && status.stunEnd() <= now
               ? false
               : !"heath_ice_funeral".equals(cast.moveId())
                  || ClientHeathEffects.events(cast.entityId(), cast.startTick())
                     .stream()
                     .noneMatch(e -> e.event().equals("backlash") && now >= e.tick() && now < e.value());
         }
      }
   }

   private static Quaternionf turn(double pitch, double yaw, double roll) {
      return new Quaternionf().rotationYXZ((float)yaw, (float)pitch, (float)roll);
   }

   private static Vector3f socket(ComboOneMotion.Pose pose, float x, float y) {
      int hi = 1;

      while (hi < HEIGHTS.length - 1 && HEIGHTS[hi] < y) {
         hi++;
      }

      int lo = hi - 1;
      Vector3f lower = new Vector3f(x, y - HEIGHTS[lo], 0.0F).rotate(pose.spineRotation(lo)).add(pose.spineOffset(lo));
      Vector3f upper = new Vector3f(x, y - HEIGHTS[hi], 0.0F).rotate(pose.spineRotation(hi)).add(pose.spineOffset(hi));
      return lower.lerp(upper, (y - HEIGHTS[lo]) / (HEIGHTS[hi] - HEIGHTS[lo]));
   }

   static ComboOneMotion.Pose articulated(ComboOneMotion.Pose base, ComboOneMotion.Pose gait, boolean walking, float hit, float backlash) {
      if (!walking && hit == 0.0F && backlash == 0.0F) {
         return base;
      } else {
         ComboOneMotion.Pose out = ComboOneMotion.writable();
         out.setBlend(base, base, 0.0F);
         int chest = HEIGHTS.length - 2;
         Quaternionf flinch = turn(0.15 * hit / chest, 0.055 * hit / chest, 0.0);
         Quaternionf slump = turn(-0.42 / chest, -0.1 / chest, -0.12 / chest);
         Quaternionf correction = new Quaternionf();
         if (walking) {
            out.boneOffset(ROOT).set(0.0F, gait.boneOffset(ROOT).y, 0.0F);
            out.spineOffset(0).set(gait.spineOffset(0));
            out.spineRotation(0).set(gait.spineRotation(0));
            Quaternionf delta = base.spineRotation(0).mul(gait.spineRotation(0).conjugate(new Quaternionf()), new Quaternionf());
            correction.slerp(delta, 1.0F / chest);
         }

         for (int i = 1; i < HEIGHTS.length; i++) {
            Quaternionf previous = base.spineRotation(i - 1);
            Vector3f displacement = base.spineOffset(i).sub(base.spineOffset(i - 1), new Vector3f());
            previous.transformInverse(displacement);
            out.spineRotation(i - 1).transform(displacement);
            out.spineOffset(i).set(out.spineOffset(i - 1)).add(displacement);
            Quaternionf relative = previous.difference(base.spineRotation(i), new Quaternionf());
            if (i <= chest) {
               relative.mul(flinch).slerp(slump, backlash);
            }

            out.spineRotation(i).set(out.spineRotation(i - 1)).mul(relative);
            if (walking && i <= chest) {
               out.spineRotation(i).premul(correction);
            }
         }

         out.boneRotation(BODY).set(out.spineRotation(chest));
         out.boneOffset(BODY).set(out.spineOffset(chest + 1)).sub(0.0F, 24.0F, 0.0F);
         out.boneOffset(HEAD).set(out.boneOffset(BODY));

         for (int i = 0; i < SHOULDERS.length; i++) {
            int joint = SHOULDERS[i];
            Quaternionf local = base.spineRotation(chest).difference(base.boneRotation(joint), new Quaternionf());
            out.boneRotation(joint).set(out.spineRotation(chest)).mul(local.slerp(HANGING[i], backlash));
            if (joint != HEAD) {
               float x = joint == RIGHT_ARM ? 5.0F : -5.0F;
               out.boneOffset(joint).set(socket(out, x, 22.0F)).sub(x, 22.0F, 0.0F);
               out.boneRotation(joint + 1).slerp(joint == RIGHT_ARM ? RIGHT_ELBOW : LEFT_ELBOW, backlash);
            }
         }

         if (walking) {
            for (int thigh : new int[]{RIGHT_LEG, LEFT_LEG}) {
               out.boneRotation(thigh).set(gait.boneRotation(thigh));
               out.boneOffset(thigh).set(gait.boneOffset(thigh));
               out.boneRotation(thigh + 1).set(gait.boneRotation(thigh + 1));
            }
         }

         return out;
      }
   }

   public static ComboOneMotion.Pose pose(
      ComboOneMotion.Pose base, LivingEntity owner, CastStartPayload cast, double tick, double now, CloverUnrealMove.Timeline timeline
   ) {
      double speed = Math.hypot(owner.getX() - owner.xo, owner.getZ() - owner.zo);
      CloverHeathStatus status = CloverHeathStatus.of(owner);
      boolean walking = speed > 0.01 && status.castSpeed() > 0.0F;
      boolean funeral = "heath_ice_funeral".equals(cast.moveId());
      float weight = (float)Math.clamp(Math.min(tick / 2.0, (timeline.end() - tick) / 4.0), 0.0, 1.0);
      ComboOneMotion.Pose gait = base;
      if (walking || weight < 1.0F) {
         String name = walking
            ? (speed > 0.24 ? "ue_melee_s2_run_fast_loop_ip" : "ue_melee_s2_walk_f_0_loop_ip")
            : (status.guarding() ? "ue_melee_s2_block_idle" : "ue_idle_01");
         gait = ComboOneMotion.take(CloverUnrealMove.loopedPose(name, now / 20.0), false);
      }

      ComboOneMotion.Pose body = articulated(base, gait, walking, funeral ? (float)recoil(cast, tick) : 0.0F, funeral ? (float)stun(cast, tick) : 0.0F);
      if (walking) {
         Vector3f var10000 = body.boneOffset(ROOT);
         var10000.y = var10000.y + (float)(16.0 * timeline.lift(tick));
      }

      ComboOneMotion.Pose posed = ComboOneMotion.blend(gait, body, weight);
      if ("heath_rime_dial".equals(cast.moveId())) {
         Vector3f root = posed.boneOffset(ROOT);
         root.set(0.0F, root.y, 0.0F);
      }

      return posed;
   }
}
