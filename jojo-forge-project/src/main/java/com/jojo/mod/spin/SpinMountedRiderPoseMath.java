package com.jojo.mod.spin;

import net.minecraft.util.Mth;

public final class SpinMountedRiderPoseMath {
   public static final float MAX_VIEW_YAW_FROM_HORSE = 179.0F;
   public static final float LEFT_HAND_GRIP_RELEASE_RATIO = 0.45F;
   public static final float LEFT_HAND_GRIP_RELEASE_YAW = 80.549995F;
   public static final float TORSO_STOP_AFTER_GRIP_DEGREES = 20.0F;
   public static final float MAX_TORSO_YAW_FROM_HORSE = 100.549995F;
   public static final float MAX_BODY_LEAN_RADIANS = 0.87266463F;
   public static final float MIN_BODY_LEAN_RADIANS = 0.0F;

   private SpinMountedRiderPoseMath() {
   }

   public static float clampRelativeViewYaw(float relativeYaw) {
      return Mth.clamp(relativeYaw, -179.0F, 179.0F);
   }

   public static float clampTorsoRelativeYaw(float relativeYaw) {
      return Mth.clamp(relativeYaw, -100.549995F, 100.549995F);
   }

   public static float clampViewYaw(float horseYaw, float requestedViewYaw) {
      float relative = Mth.wrapDegrees(requestedViewYaw - horseYaw);
      return horseYaw + clampRelativeViewYaw(relative);
   }

   public static float relativeViewYaw(float horseYaw, float viewYaw) {
      return clampRelativeViewYaw(Mth.wrapDegrees(viewYaw - horseYaw));
   }

   public static float screenOnlyBodyYawRadians(float renderedBodyYaw, float viewYaw) {
      return Mth.wrapDegrees(viewYaw - renderedBodyYaw) * 0.017453292F;
   }

   public static float upperBodyWorldYaw(float horseYaw, float viewYaw) {
      return viewYaw;
   }

   public static float wholeBodyYaw(float horseYaw, float viewYaw) {
      return upperBodyWorldYaw(horseYaw, viewYaw);
   }

   public static float bodyLeanRadians(float horseYaw, float viewYaw) {
      return bodyLeanRadiansFromRelativeYaw(relativeViewYaw(horseYaw, viewYaw));
   }

   public static float bodyLeanRadiansFromRelativeYaw(float relativeYaw) {
      float normalized = Mth.clamp(Math.abs(relativeYaw) / 179.0F, 0.0F, 1.0F);
      float smooth = normalized * normalized * (3.0F - 2.0F * normalized);
      return Mth.lerp(smooth, 0.87266463F, 0.0F);
   }

   public static boolean shouldUseLeftHandNeckGrip(float relativeYaw) {
      return Math.abs(relativeYaw) < 80.549995F;
   }
}
