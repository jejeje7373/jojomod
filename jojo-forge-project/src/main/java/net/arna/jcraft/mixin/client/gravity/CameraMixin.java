package net.arna.jcraft.mixin.client.gravity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.arna.jcraft.common.gravity.RotationAnimation;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.CompatMath;
import net.minecraft.client.Camera;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {Camera.class},
   priority = 1001
)
public abstract class CameraMixin {
   @Shadow
   private Entity entity;
   @Shadow
   @Final
   private Quaternionf rotation;
   @Shadow
   private float eyeHeightOld;
   @Shadow
   private float eyeHeight;
   private float storedTickDelta = 0.0F;

   @Shadow
   protected abstract void setPosition(double var1, double var3, double var5);

   @Inject(
      method = {"setup"},
      at = {@At("HEAD")}
   )
   private void inject_update(BlockGetter area, Entity entity, boolean detached, boolean thirdPersonReverse, float tickDelta, CallbackInfo ci) {
      this.storedTickDelta = tickDelta;
   }

   @WrapOperation(
      method = {"setup"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Camera;setPosition(DDD)V",
         ordinal = 0
      )}
   )
   private void wrapOperation_update_setPos_0(
      Camera camera,
      double x,
      double y,
      double z,
      Operation<Void> original,
      BlockGetter area,
      Entity entity,
      boolean thirdPerson,
      boolean inverseView,
      float tickDelta
   ) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      Optional<RotationAnimation> animationOptional = GravityChangerAPI.getGravityAnimation(entity);
      if (animationOptional.isEmpty()) {
         original.call(new Object[]{this, x, y, z});
      } else {
         RotationAnimation animation = animationOptional.get();
         if (gravityDirection == Direction.DOWN && !animation.isInAnimation()) {
            original.call(new Object[]{this, x, y, z});
         } else {
            long timeMs = entity.level().getGameTime() * 50L + (long)(this.storedTickDelta * 50.0F);
            Quaternionf gravityRotation = animation.getCurrentGravityRotation(gravityDirection, timeMs).conjugate();
            double entityX = Mth.lerp((double)tickDelta, entity.xOld, entity.getX());
            double entityY = Mth.lerp((double)tickDelta, entity.yOld, entity.getY());
            double entityZ = Mth.lerp((double)tickDelta, entity.zOld, entity.getZ());
            double currentCameraY = (double)Mth.lerp(tickDelta, this.eyeHeightOld, this.eyeHeight);
            Vector3f eyeOffset = new Vector3f(0.0F, (float)currentCameraY, 0.0F);
            eyeOffset.rotate(gravityRotation);
            original.call(new Object[]{this, entityX + (double)eyeOffset.x(), entityY + (double)eyeOffset.y(), entityZ + (double)eyeOffset.z()});
         }
      }
   }

   @Inject(
      method = {"setRotation"},
      at = {@At(
         value = "INVOKE",
         target = "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;",
         shift = Shift.AFTER,
         remap = false
      )}
   )
   private void inject_setRotation(CallbackInfo ci) {
      if (this.entity != null) {
         Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.entity);
         Optional<RotationAnimation> animationOptional = GravityChangerAPI.getGravityAnimation(this.entity);
         if (animationOptional.isEmpty()) {
            return;
         }

         RotationAnimation animation = animationOptional.get();
         if (gravityDirection == Direction.DOWN && !animation.isInAnimation()) {
            return;
         }

         long timeMs = this.entity.level().getGameTime() * 50L + (long)(this.storedTickDelta * 50.0F);
         Quaternionf rotation = animation.getCurrentGravityRotation(gravityDirection, timeMs).conjugate();
         Quaternionf product = CompatMath.hamiltonProduct(rotation, this.rotation);
         this.rotation.set(product.x(), product.y(), product.z(), product.w());
      }
   }
}
