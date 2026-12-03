package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.control.LookControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({LookControl.class})
public abstract class LookControlMixin {
   @Redirect(
      method = {"getWantedY(Lnet/minecraft/world/entity/Entity;)D"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getEyeY()D"
      )
   )
   private static double redirect_getLookingHeightForgetEyeY_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getEyeY() : entity.getEyePosition().y;
   }

   @Redirect(
      method = {"setLookAt(Lnet/minecraft/world/entity/Entity;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getX()D",
         ordinal = 0
      )
   )
   private double redirect_lookAt_getX_0_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getX() : entity.getEyePosition().x;
   }

   @Redirect(
      method = {"setLookAt(Lnet/minecraft/world/entity/Entity;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getZ()D",
         ordinal = 0
      )
   )
   private double redirect_lookAt_getZ_0_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getZ() : entity.getEyePosition().z;
   }

   @Redirect(
      method = {"setLookAt(Lnet/minecraft/world/entity/Entity;FF)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getX()D",
         ordinal = 0
      )
   )
   private double redirect_lookAt_getX_0_1(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getX() : entity.getEyePosition().x;
   }

   @Redirect(
      method = {"setLookAt(Lnet/minecraft/world/entity/Entity;FF)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getZ()D",
         ordinal = 0
      )
   )
   private double redirect_lookAt_getZ_0_1(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getZ() : entity.getEyePosition().z;
   }
}
