package net.arna.jcraft.common.gravity;

import net.arna.jcraft.common.gravity.util.QuaternionUtil;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class RotationAnimation {
   private boolean inAnimation = false;
   private Quaternionf startGravityRotation;
   private Quaternionf endGravityRotation;
   private long startTimeMs;
   private long endTimeMs;

   public void applyRotationAnimation(Direction newGravity, Direction prevGravity, long durationTimeMs, Entity entity, long timeMs, boolean rotateView) {
      if (durationTimeMs == 0L) {
         this.inAnimation = false;
      } else {
         Validate.notNull(entity);
         Vec3 newLookingDirection = this.getNewLookingDirection(newGravity, prevGravity, entity);
         Quaternionf oldViewRotation = QuaternionUtil.getViewRotation(entity.getXRot(), entity.getYRot());
         Quaternionf currentAnimatedGravityRotation = this.getCurrentGravityRotation(prevGravity, timeMs);
         Quaternionf currentAnimatedCameraRotation = QuaternionUtil.mult(oldViewRotation, currentAnimatedGravityRotation);
         Quaternionf newEndGravityRotation = RotationUtil.getWorldRotationQuaternion(newGravity);
         Vec2 newYawAndPitch = RotationUtil.vecToRot(RotationUtil.vecWorldToPlayer(newLookingDirection, newGravity));
         float newPitch = newYawAndPitch.y;
         float newYaw = newYawAndPitch.x;
         float deltaYaw = newYaw - entity.getYRot();
         float deltaPitch = newPitch - entity.getXRot();
         entity.setYRot(entity.getYRot() + deltaYaw);
         entity.setXRot(entity.getXRot() + deltaPitch);
         entity.yRotO += deltaYaw;
         entity.xRotO += deltaPitch;
         if (entity instanceof LivingEntity livingEntity) {
            livingEntity.yBodyRot += deltaYaw;
            livingEntity.yBodyRotO += deltaYaw;
            livingEntity.yHeadRot += deltaYaw;
            livingEntity.yHeadRotO += deltaYaw;
         }

         Quaternionf newViewRotation = QuaternionUtil.getViewRotation(entity.getXRot(), entity.getYRot());
         Quaternionf animationStartGravityRotation = QuaternionUtil.mult(QuaternionUtil.inversed(newViewRotation), currentAnimatedCameraRotation);
         this.inAnimation = true;
         this.startGravityRotation = animationStartGravityRotation;
         this.endGravityRotation = newEndGravityRotation;
         this.startTimeMs = timeMs;
         this.endTimeMs = timeMs + durationTimeMs;
      }
   }

   private Vec3 getNewLookingDirection(Direction newGravity, Direction prevGravity, Entity player) {
      Vec3 oldLookingDirection = RotationUtil.vecPlayerToWorld(RotationUtil.rotToVec(player.getYRot(), player.getXRot()), prevGravity);
      if (newGravity == prevGravity.getOpposite()) {
         return oldLookingDirection.scale(-1.0);
      } else {
         Quaternionf deltaRotation = QuaternionUtil.getRotationBetween(Vec3.atLowerCornerOf(prevGravity.getNormal()), Vec3.atLowerCornerOf(newGravity.getNormal()));
         Vector3f lookingDirection = oldLookingDirection.toVector3f();
         lookingDirection.rotate(deltaRotation);
         return new Vec3(lookingDirection);
      }
   }

   public Quaternionf getCurrentGravityRotation(Direction currentGravity, long timeMs) {
      if (timeMs > this.endTimeMs) {
         this.inAnimation = false;
      }

      if (!this.inAnimation) {
         return RotationUtil.getWorldRotationQuaternion(currentGravity);
      } else {
         double delta = (double)(timeMs - this.startTimeMs) / (double)(this.endTimeMs - this.startTimeMs);
         return RotationUtil.interpolate(this.startGravityRotation, this.endGravityRotation, mapProgress((float)delta));
      }
   }

   private static float mapProgress(float delta) {
      return Mth.clamp(delta * delta * (3.0F - 2.0F * delta), 0.0F, 1.0F);
   }

   public void toNbt(CompoundTag nbt) {
      nbt.putBoolean("InAnimation", this.inAnimation);
      if (this.inAnimation) {
         nbt.putFloat("Q0X", this.startGravityRotation.x());
         nbt.putFloat("Q0Y", this.startGravityRotation.y());
         nbt.putFloat("Q0Z", this.startGravityRotation.z());
         nbt.putFloat("Q0W", this.startGravityRotation.w());
         nbt.putFloat("Q1X", this.endGravityRotation.x());
         nbt.putFloat("Q1Y", this.endGravityRotation.y());
         nbt.putFloat("Q1Z", this.endGravityRotation.z());
         nbt.putFloat("Q1W", this.endGravityRotation.w());
         nbt.putLong("StartTime", this.startTimeMs);
         nbt.putLong("EndTime", this.endTimeMs);
      }
   }

   public void fromNbt(CompoundTag nbt) {
      this.inAnimation = nbt.getBoolean("InAnimation");
      if (this.inAnimation) {
         this.startGravityRotation = new Quaternionf(nbt.getFloat("Q0X"), nbt.getFloat("Q0Y"), nbt.getFloat("Q0Z"), nbt.getFloat("Q0W"));
         this.endGravityRotation = new Quaternionf(nbt.getFloat("Q1X"), nbt.getFloat("Q1Y"), nbt.getFloat("Q1Z"), nbt.getFloat("Q1W"));
         this.startTimeMs = nbt.getLong("StartTime");
         this.endTimeMs = nbt.getLong("EndTime");
      }
   }

   public boolean isInAnimation() {
      return this.inAnimation;
   }
}
