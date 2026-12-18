package com.blockclover.client.magic.anim;

import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverUnrealMove;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CloverMarsPose {
   private static final float[] HEIGHTS = ComboOneMotion.spineHeights();
   private static final int BODY = CloverUnrealMove.BONES.indexOf("bipedBody");
   private static final int HEAD = CloverUnrealMove.BONES.indexOf("bipedHead");
   private static final int RIGHT_ARM = CloverUnrealMove.BONES.indexOf("bipedRightArm");
   private static final int LEFT_ARM = CloverUnrealMove.BONES.indexOf("bipedLeftArm");

   private CloverMarsPose() {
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

   public static ComboOneMotion.Pose pitchHarpe(ComboOneMotion.Pose base, double pitchRad, double tick) {
      CloverMarsGeometry.HarpePitch p = CloverMarsGeometry.harpePosePitch(pitchRad, tick);
      if (Math.abs(p.spine()) < 1.0E-5 && Math.abs(p.rightArm()) < 1.0E-5 && Math.abs(p.leftArm()) < 1.0E-5 && Math.abs(p.head()) < 1.0E-5) {
         return base;
      } else {
         ComboOneMotion.Pose out = ComboOneMotion.writable();
         out.setBlend(base, base, 0.0F);
         int chest = HEIGHTS.length - 2;
         Quaternionf share = new Quaternionf().rotationX((float)(p.spine() / Math.max(1, chest)));

         for (int i = 1; i < HEIGHTS.length; i++) {
            Quaternionf prevBase = base.spineRotation(i - 1);
            Vector3f disp = base.spineOffset(i).sub(base.spineOffset(i - 1), new Vector3f());
            prevBase.transformInverse(disp);
            out.spineRotation(i - 1).transform(disp);
            out.spineOffset(i).set(out.spineOffset(i - 1)).add(disp);
            Quaternionf rel = prevBase.difference(base.spineRotation(i), new Quaternionf());
            out.spineRotation(i).set(out.spineRotation(i - 1)).mul(rel);
            if (i <= chest) {
               out.spineRotation(i).premul(share);
            }
         }

         out.boneRotation(BODY).set(out.spineRotation(chest));
         out.boneOffset(BODY).set(out.spineOffset(chest + 1)).sub(0.0F, 24.0F, 0.0F);
         out.boneOffset(HEAD).set(out.boneOffset(BODY));
         Quaternionf localHead = base.spineRotation(chest).difference(base.boneRotation(HEAD), new Quaternionf());
         out.boneRotation(HEAD).set(out.spineRotation(chest)).mul(localHead);
         if (Math.abs(p.head()) > 1.0E-5) {
            out.boneRotation(HEAD).premul(new Quaternionf().rotationX((float)p.head()));
         }

         for (int joint : new int[]{RIGHT_ARM, LEFT_ARM}) {
            double armAngle = joint == RIGHT_ARM ? p.rightArm() : p.leftArm();
            Quaternionf localArm = base.spineRotation(chest).difference(base.boneRotation(joint), new Quaternionf());
            out.boneRotation(joint).set(out.spineRotation(chest)).mul(localArm);
            if (Math.abs(armAngle) > 1.0E-5) {
               out.boneRotation(joint).premul(new Quaternionf().rotationX((float)armAngle));
            }

            float x = joint == RIGHT_ARM ? 5.0F : -5.0F;
            out.boneOffset(joint).set(socket(out, x, 22.0F)).sub(x, 22.0F, 0.0F);
         }

         return out;
      }
   }
}
