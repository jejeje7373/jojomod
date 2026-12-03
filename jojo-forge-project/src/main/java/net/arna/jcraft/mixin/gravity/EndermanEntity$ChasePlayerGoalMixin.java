package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan.EndermanFreezeWhenLookedAt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({EndermanFreezeWhenLookedAt.class})
public abstract class EndermanEntity$ChasePlayerGoalMixin {
   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getEyeY()D",
         ordinal = 0
      )
   )
   private double redirect_tick_getEyeY_0(LivingEntity livingEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(livingEntity);
      return gravityDirection == Direction.DOWN ? livingEntity.getEyeY() : livingEntity.getEyePosition().y;
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getX()D",
         ordinal = 0
      )
   )
   private double redirect_tick_getX_0(LivingEntity livingEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(livingEntity);
      return gravityDirection == Direction.DOWN ? livingEntity.getX() : livingEntity.getEyePosition().x;
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getZ()D",
         ordinal = 0
      )
   )
   private double redirect_tick_getZ_0(LivingEntity livingEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(livingEntity);
      return gravityDirection == Direction.DOWN ? livingEntity.getZ() : livingEntity.getEyePosition().z;
   }
}
