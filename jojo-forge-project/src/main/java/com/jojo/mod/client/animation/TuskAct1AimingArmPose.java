package com.jojo.mod.client.animation;

import com.jojo.mod.client.effect.TuskNativeArmState;
import com.jojo.mod.stand.tusk.TuskAnimationNames;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class TuskAct1AimingArmPose {
   private static final float MAX_PITCH_RADIANS = 1.553343F;
   private static final float ON_FOOT_Z_DOWNWARD_CORRECTION = 0.10471976F;

   private TuskAct1AimingArmPose() {
   }

   public static TuskAct1AimingArmPose.Snapshot apply(LivingEntity entity, EntityModel<?> entityModel) {
      if (entity instanceof Player player && entityModel instanceof HumanoidModel<?> model && ClientPlayerAnimationHandler.hasActiveTuskArmAnimation(player)) {
         String animationName = ClientPlayerAnimationHandler.getActiveTuskArmAnimationName(player);
         if (TuskAnimationNames.isArmAnimation(animationName) && !"tusk_arm_stop".equals(animationName)) {
            List<TuskAct1AimingArmPose.PartSnapshot> parts = new ArrayList<>(4);
            capture(parts, model.rightArm);
            capture(parts, model.leftArm);
            if (model instanceof PlayerModel<?> playerModel) {
               capture(parts, playerModel.rightSleeve);
               capture(parts, playerModel.leftSleeve);
            }

            Vec3 automaticAim = TuskWormholeClientState.getAutomaticAimDirection(player);
            float pitchDifference;
            float yawDifference;
            if (automaticAim.lengthSqr() > 1.0E-8) {
               double horizontal = Math.sqrt(automaticAim.x * automaticAim.x + automaticAim.z * automaticAim.z);
               pitchDifference = Mth.clamp((float)Mth.atan2(-automaticAim.y, horizontal), -1.553343F, 1.553343F);
               float targetYaw = (float)(Mth.atan2(-automaticAim.x, automaticAim.z) * 57.2957763671875);
               yawDifference = Mth.wrapDegrees(targetYaw - player.yBodyRot) * 0.017453292F;
            } else {
               pitchDifference = Mth.clamp(model.head.xRot - model.body.xRot, -1.553343F, 1.553343F);
               yawDifference = Mth.wrapDegrees((model.head.yRot - model.body.yRot) * 57.295776F) * 0.017453292F;
            }

            if (automaticAim.lengthSqr() <= 1.0E-8 && !player.isPassenger() && TuskAnimationNames.isZArmAnimation(animationName)) {
               pitchDifference = Mth.clamp(model.head.xRot + 0.10471976F, -1.553343F, 1.553343F);
            }

            model.rightArm.xRot += pitchDifference;
            model.leftArm.xRot += pitchDifference;
            model.rightArm.yRot += yawDifference;
            model.leftArm.yRot += yawDifference;
            if (model instanceof PlayerModel<?> playerModel) {
               copyRotationAndPosition(model.rightArm, playerModel.rightSleeve);
               copyRotationAndPosition(model.leftArm, playerModel.leftSleeve);
            }

            return new TuskAct1AimingArmPose.Snapshot(parts);
         }

         return TuskAct1AimingArmPose.Snapshot.EMPTY;
      } else if (entity instanceof Player player && entityModel instanceof HumanoidModel<?> model && TuskNativeArmState.isLocalPlayerAiming(player)) {
         Minecraft mc = Minecraft.getInstance();
         float aim = TuskNativeArmState.getAimProgress(mc != null ? mc.getFrameTime() : 0.0F);
         if (aim <= 0.01F) {
            return TuskAct1AimingArmPose.Snapshot.EMPTY;
         }
         List<TuskAct1AimingArmPose.PartSnapshot> parts = new ArrayList<>(2);
         capture(parts, model.rightArm);
         if (model instanceof PlayerModel<?> playerModel) {
            capture(parts, playerModel.rightSleeve);
         }

         float targetX = -1.55F + Mth.clamp(model.head.xRot, -1.35F, 1.35F);
         float targetY = Mth.clamp(model.head.yRot, -0.85F, 0.85F) - 0.08F;
         float targetZ = -0.04F;
         model.rightArm.xRot = Mth.lerp(aim, model.rightArm.xRot, targetX);
         model.rightArm.yRot = Mth.lerp(aim, model.rightArm.yRot, targetY);
         model.rightArm.zRot = Mth.lerp(aim, model.rightArm.zRot, targetZ);
         if (model instanceof PlayerModel<?> playerModel) {
            copyRotationAndPosition(model.rightArm, playerModel.rightSleeve);
         }
         return new TuskAct1AimingArmPose.Snapshot(parts);
      }

      return TuskAct1AimingArmPose.Snapshot.EMPTY;
   }

   private static void copyRotationAndPosition(ModelPart source, ModelPart target) {
      target.x = source.x;
      target.y = source.y;
      target.z = source.z;
      target.xRot = source.xRot;
      target.yRot = source.yRot;
      target.zRot = source.zRot;
   }

   private static void capture(List<TuskAct1AimingArmPose.PartSnapshot> parts, ModelPart part) {
      parts.add(new TuskAct1AimingArmPose.PartSnapshot(part));
   }

   private static final class PartSnapshot {
      private final ModelPart part;
      private final float x;
      private final float y;
      private final float z;
      private final float xRot;
      private final float yRot;
      private final float zRot;

      private PartSnapshot(ModelPart part) {
         this.part = part;
         this.x = part.x;
         this.y = part.y;
         this.z = part.z;
         this.xRot = part.xRot;
         this.yRot = part.yRot;
         this.zRot = part.zRot;
      }

      private void restore() {
         this.part.x = this.x;
         this.part.y = this.y;
         this.part.z = this.z;
         this.part.xRot = this.xRot;
         this.part.yRot = this.yRot;
         this.part.zRot = this.zRot;
      }
   }

   public static final class Snapshot {
      private static final TuskAct1AimingArmPose.Snapshot EMPTY = new TuskAct1AimingArmPose.Snapshot(List.of());
      private final List<TuskAct1AimingArmPose.PartSnapshot> parts;
      private boolean restored;

      private Snapshot(List<TuskAct1AimingArmPose.PartSnapshot> parts) {
         this.parts = parts;
      }

      public void restore() {
         if (!this.restored) {
            this.restored = true;

            for (int index = this.parts.size() - 1; index >= 0; index--) {
               this.parts.get(index).restore();
            }
         }
      }
   }
}
