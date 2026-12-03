package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({Witch.class})
public abstract class WitchEntityMixin {
   @ModifyVariable(
      method = {"performRangedAttack"},
      at = @At(
         value = "INVOKE_ASSIGN",
         target = "Lnet/minecraft/world/entity/LivingEntity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"
      )
   )
   private Vec3 modify_attack_Vec3d_0(Vec3 value, LivingEntity target, float pullProgress) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN ? value : RotationUtil.vecPlayerToWorld(value, gravityDirection);
   }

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
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getEyeHeight() - 1.100000023841858, 0.0, gravityDirection)).x;
   }

   @Redirect(
      method = {"performRangedAttack"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getEyeY()D"
      )
   )
   private double redirect_attack_getEyeY_0(LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? target.getEyeY()
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getEyeHeight() - 1.100000023841858, 0.0, gravityDirection)).y
            + 1.100000023841858;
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
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getEyeHeight() - 1.100000023841858, 0.0, gravityDirection)).z;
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
