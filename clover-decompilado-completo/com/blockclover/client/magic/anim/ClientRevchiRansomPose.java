package com.blockclover.client.magic.anim;

import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverFpArmPlayer;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.RevchiReleasePoseMath;
import com.blockclover.skill.SkillCueState;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ClientRevchiRansomPose {
   public static final String POINT_CAST_TAKE = "ue_point_cast";
   private static final float[] HEIGHTS = ComboOneMotion.spineHeights();
   private static final int BODY = CloverUnrealMove.BONES.indexOf("bipedBody");
   private static final int HEAD = CloverUnrealMove.BONES.indexOf("bipedHead");
   private static final int RIGHT_ARM = CloverUnrealMove.BONES.indexOf("bipedRightArm");
   private static final int LEFT_ARM = CloverUnrealMove.BONES.indexOf("bipedLeftArm");
   private static final int[] UPPER_JOINTS = new int[]{HEAD, RIGHT_ARM, LEFT_ARM};
   @Nullable
   private static Boolean takeAvailable;

   private ClientRevchiRansomPose() {
   }

   @Nullable
   public static SkillCueState activeCue(int entityId, double now) {
      if (!ClientSkills.enabled()) {
         return null;
      } else {
         SkillCueState best = null;

         for (SkillCueState cue : ClientSkills.cues(entityId)) {
            if ("revchi_loose_end_cast".equals(cue.kind()) && now >= cue.from() && now < cue.until() && (best == null || cue.from() > best.from())) {
               best = cue;
            }
         }

         return best;
      }
   }

   public static boolean hasPointCastTake() {
      Boolean cached = takeAvailable;
      if (cached != null) {
         return cached;
      } else {
         boolean ok = CloverUnrealMove.class.getResourceAsStream("/assets/blockclover/animations/unreal/ue_point_cast.json") != null;
         takeAvailable = ok;
         return ok;
      }
   }

   public static ComboOneMotion.Pose overlay(ComboOneMotion.Pose base, LivingEntity entity, double now) {
      SkillCueState cue = activeCue(entity.getId(), now);
      if (cue != null && hasPointCastTake()) {
         double age = now - cue.from();
         double end = Math.max(1.0, (double)cue.ticks());
         double weight = RevchiReleasePoseMath.releaseWeight(age, end);
         if (weight <= 1.0E-4) {
            return base;
         } else {
            double sec = RevchiReleasePoseMath.pointSeconds(age);
            ComboOneMotion.Pose upper = ComboOneMotion.take(CloverUnrealMove.fighterPose("ue_point_cast", sec), false);
            return blendUpperBody(base, upper, (float)weight);
         }
      } else {
         return base;
      }
   }

   @Nullable
   public static CloverClipCore.ArmPose firstPersonArm(LivingEntity entity, double now, CloverClipCore.ArmPose rest) {
      SkillCueState cue = activeCue(entity.getId(), now);
      if (cue != null && hasPointCastTake()) {
         double age = now - cue.from();
         double end = Math.max(1.0, (double)cue.ticks());
         double weight = RevchiReleasePoseMath.releaseWeight(age, end);
         if (weight <= 1.0E-4) {
            return null;
         } else {
            double sec = RevchiReleasePoseMath.pointSeconds(age);
            ComboOneMotion.Pose upper = ComboOneMotion.take(CloverUnrealMove.fighterPose("ue_point_cast", sec), false);
            Vector3f tip = new Vector3f(6.0F, 12.0F, 0.0F);
            upper.boneMatrix("bipedRightForearm", 12.0F, new Matrix4f()).transformPosition(tip);
            CloverClipCore.ArmPose target = RevchiReleasePoseMath.releaseSleeve(new double[]{tip.x, tip.y, tip.z});
            return CloverFpArmPlayer.lerp(rest, target, weight);
         }
      } else {
         return null;
      }
   }

   private static ComboOneMotion.Pose blendUpperBody(ComboOneMotion.Pose base, ComboOneMotion.Pose upper, float weight) {
      ComboOneMotion.Pose out = ComboOneMotion.writable();
      out.setBlend(base, base, 0.0F);
      int chest = HEIGHTS.length - 2;

      for (int i = 0; i < HEIGHTS.length; i++) {
         float height = Math.min(1.0F, (float)i / chest);
         float stationWeight = weight * (0.7F - 0.16F * height);
         out.spineRotation(i).set(base.spineRotation(i)).slerp(upper.spineRotation(i), stationWeight);
         if (i != 0) {
            Vector3f disp = base.spineOffset(i).sub(base.spineOffset(i - 1), new Vector3f());
            base.spineRotation(i - 1).transformInverse(disp);
            out.spineRotation(i - 1).transform(disp);
            out.spineOffset(i).set(out.spineOffset(i - 1)).add(disp);
         }
      }

      out.boneRotation(BODY).set(out.spineRotation(chest));
      out.boneOffset(BODY).set(out.spineOffset(chest + 1)).sub(0.0F, 24.0F, 0.0F);
      out.boneOffset(HEAD).set(out.boneOffset(BODY));

      for (int joint : UPPER_JOINTS) {
         float jointWeight = weight * (joint == LEFT_ARM ? 0.18F : (joint == HEAD ? 0.85F : 1.0F));
         out.boneRotation(joint).set(base.boneRotation(joint)).slerp(upper.boneRotation(joint), jointWeight);
         if (joint != HEAD) {
            float x = joint == RIGHT_ARM ? 5.0F : -5.0F;
            out.boneOffset(joint).set(socket(out, x, 22.0F)).sub(x, 22.0F, 0.0F);
            out.boneRotation(joint + 1).set(base.boneRotation(joint + 1)).slerp(upper.boneRotation(joint + 1), jointWeight);
         }
      }

      return out;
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
}
