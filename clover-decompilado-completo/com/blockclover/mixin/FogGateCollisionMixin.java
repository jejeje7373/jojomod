package com.blockclover.mixin;

import com.blockclover.encounter.FogGateTravel;
import com.blockclover.encounter.SoftWalls;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Entity.class})
abstract class FogGateCollisionMixin {
   @Shadow
   protected abstract AABB makeBoundingBox();

   @ModifyVariable(
      method = {"collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"},
      at = @At("HEAD"),
      argsOnly = true
   )
   private Vec3 blockclover$gateMotion(Vec3 delta) {
      return SoftWalls.clipMovement((Entity)this, delta);
   }

   @ModifyReturnValue(
      method = {"collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"},
      at = {@At("RETURN")}
   )
   private Vec3 blockclover$gateStep(Vec3 delta) {
      Entity mover = (Entity)this;
      Vec3 step = SoftWalls.clipMovement(mover, delta);
      return step != delta && !mover.level().noCollision(mover, mover.getBoundingBox().move(step)) ? Vec3.ZERO : step;
   }

   @Inject(
      method = {"setPos(DDD)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$gatePlacement(double x, double y, double z, CallbackInfo ci) {
      Entity mover = (Entity)this;
      Player player = SoftWalls.mover(mover);
      if (player != null && SoftWalls.active(player) && !FogGateTravel.transferring(player)) {
         Vec3 from = player.position();
         Vec3 target = mover == player ? new Vec3(x, y, z) : from.add(x - mover.getX(), y - mover.getY(), z - mover.getZ());
         Vec3 safe = SoftWalls.clipDestination(player, target);
         if (target != safe) {
            Vec3 next = mover == player ? safe : mover.position().add(safe.subtract(from));
            if (mover == player || mover.level().noCollision(mover, mover.getBoundingBox().move(next.subtract(mover.position())))) {
               mover.setPosRaw(next.x, next.y, next.z);
               mover.setBoundingBox(this.makeBoundingBox());
            }

            mover.horizontalCollision = true;
            ci.cancel();
         }
      }
   }
}
