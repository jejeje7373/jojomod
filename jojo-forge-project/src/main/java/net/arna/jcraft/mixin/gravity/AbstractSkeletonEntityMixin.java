package net.arna.jcraft.mixin.gravity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({AbstractSkeleton.class})
public abstract class AbstractSkeletonEntityMixin {
   @ModifyExpressionValue(
      method = {"performRangedAttack"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getX()D"
      )}
   )
   private double jcraft$attack_getX_0(double original, @Local(argsOnly = true,ordinal = 0) LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? original
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getBbHeight() * 0.3333333333333333, 0.0, gravityDirection)).x;
   }

   @ModifyExpressionValue(
      method = {"performRangedAttack"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getY(D)D"
      )}
   )
   private double jcraft$attack_getBodyY_0(double original, @Local(argsOnly = true,ordinal = 0) LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? original
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getBbHeight() * 0.3333333333333333, 0.0, gravityDirection)).y;
   }

   @ModifyExpressionValue(
      method = {"performRangedAttack"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getZ()D"
      )}
   )
   private double jcraft$attack_getZ_0(double original, @Local(argsOnly = true,ordinal = 0) LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? original
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getBbHeight() * 0.3333333333333333, 0.0, gravityDirection)).z;
   }

   @ModifyExpressionValue(
      method = {"performRangedAttack"},
      at = {@At(
         value = "INVOKE",
         target = "Ljava/lang/Math;sqrt(D)D"
      )}
   )
   private double jcraft$attack_sqrt_0(double original, @Local(argsOnly = true,ordinal = 0) LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN ? original : Math.sqrt(original);
   }
}
