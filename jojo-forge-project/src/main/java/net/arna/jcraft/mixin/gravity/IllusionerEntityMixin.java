package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Illusioner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({Illusioner.class})
public abstract class IllusionerEntityMixin {
   @Redirect(
      method = {"performRangedAttack"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getX()D"
      )
   )
   private double redirect_attack_getX_0(LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? target.getX()
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getBbHeight() * 0.3333333333333333, 0.0, gravityDirection)).x;
   }

   @Redirect(
      method = {"performRangedAttack"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getY(D)D"
      )
   )
   private double redirect_attack_getBodyY_0(LivingEntity target, double heightScale) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? target.getY(heightScale)
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getBbHeight() * 0.3333333333333333, 0.0, gravityDirection)).y;
   }

   @Redirect(
      method = {"performRangedAttack"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getZ()D"
      )
   )
   private double redirect_attack_getZ_0(LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? target.getZ()
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getBbHeight() * 0.3333333333333333, 0.0, gravityDirection)).z;
   }

   @Redirect(
      method = {"performRangedAttack"},
      at = @At(
         value = "INVOKE",
         target = "Ljava/lang/Math;sqrt(D)D"
      )
   )
   private double redirect_attack_sqrt_0(double value, LivingEntity target, float pullProgress) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN ? Math.sqrt(value) : Math.sqrt(Math.sqrt(value));
   }
}
