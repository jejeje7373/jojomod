package net.arna.jcraft.mixin.client;

import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.math.V3;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Camera.class})
public abstract class CameraMixin {
   @Unique
   private boolean wasDetached = false;
   @Unique
   private final V3 inertia = new V3();
   @Shadow
   private boolean detached;
   @Shadow
   private float eyeHeightOld;
   @Shadow
   private float eyeHeight;
   @Shadow
   private BlockGetter level;
   @Shadow
   @Final
   private MutableBlockPos blockPosition;
   @Shadow
   private Vec3 position;

   @Inject(
      method = {"setup"},
      cancellable = true,
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Camera;setPosition(DDD)V",
         shift = Shift.BEFORE
      )}
   )
   public void jcraft$prevSetPosUpdate(BlockGetter area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo info) {
      if (focusedEntity instanceof LivingEntity living && living.hasEffect((MobEffect)JStatusRegistry.OUT_OF_BODY.get())) {
         this.detached = true;
         info.cancel();
         if (this.detached) {
            if (!this.wasDetached) {
               this.wasDetached = true;
               return;
            }

            this.inertia.scale(0.98);
            CameraInvoker cameraInvoker = (CameraInvoker)(Object)this;
            cameraInvoker.invokeSetPos(
               this.position.x + this.inertia.x * (double)tickDelta,
               this.position.y + this.inertia.y * (double)tickDelta,
               this.position.z + this.inertia.z * (double)tickDelta
            );
            if (this.level.getBlockState(this.blockPosition).isSuffocating(area, this.blockPosition)) {
               cameraInvoker.invokeSetPos(
                  this.position.x - 1.1 * this.inertia.x * (double)tickDelta,
                  this.position.y - 1.1 * this.inertia.y * (double)tickDelta,
                  this.position.z - 1.1 * this.inertia.z * (double)tickDelta
               );
               this.inertia.scale(-0.7);
            }
         } else {
            this.inertia.set(living.getLookAngle(), -0.4);
         }
      }

      this.wasDetached = this.detached;
   }

   @Inject(
      method = {"setup"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Camera;setPosition(DDD)V",
         shift = Shift.AFTER
      )}
   )
   public void jcraft$afterSetPosUpdate(BlockGetter area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo info) {
      StandEntity<?, ?> stand = focusedEntity instanceof LivingEntity living ? JUtils.getStand(living) : null;
      if (stand != null && stand.isRemoteAndControllable()) {
         CameraInvoker cameraInvoker = (CameraInvoker)(Object)this;
         cameraInvoker.invokeSetPos(
            Mth.lerp((double)tickDelta, stand.xo, stand.getX()),
            Mth.lerp((double)tickDelta, stand.yo, stand.getY()) + (double)Mth.lerp(tickDelta, this.eyeHeightOld, this.eyeHeight),
            Mth.lerp((double)tickDelta, stand.zo, stand.getZ())
         );
         this.detached = true;
      }
   }
}
