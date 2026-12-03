package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({CrossbowItem.class})
public abstract class CrossbowItemMixin {
   @Redirect(
      method = {"shootProjectile"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getX()D"
      )
   )
   private static double redirect_shoot_getX_0(LivingEntity livingEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(livingEntity);
      return gravityDirection == Direction.DOWN
         ? livingEntity.getX()
         : livingEntity.getEyePosition().subtract(RotationUtil.vecPlayerToWorld(0.0, 0.15000000596046448, 0.0, gravityDirection)).x;
   }

   @Redirect(
      method = {"shootProjectile"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getEyeY()D"
      )
   )
   private static double redirect_shoot_getEyeY_0(LivingEntity livingEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(livingEntity);
      return gravityDirection == Direction.DOWN
         ? livingEntity.getEyeY()
         : livingEntity.getEyePosition().subtract(RotationUtil.vecPlayerToWorld(0.0, 0.15000000596046448, 0.0, gravityDirection)).y + 0.15000000596046448;
   }

   @Redirect(
      method = {"shootProjectile"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getZ()D"
      )
   )
   private static double redirect_shoot_getZ_0(LivingEntity livingEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(livingEntity);
      return gravityDirection == Direction.DOWN
         ? livingEntity.getZ()
         : livingEntity.getEyePosition().subtract(RotationUtil.vecPlayerToWorld(0.0, 0.15000000596046448, 0.0, gravityDirection)).z;
   }
}
