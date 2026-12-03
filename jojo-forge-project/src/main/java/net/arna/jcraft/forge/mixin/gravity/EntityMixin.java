package net.arna.jcraft.forge.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({Entity.class})
public abstract class EntityMixin {
   @ModifyVariable(
      method = {"lambda$updateFluidHeightAndDoFluidPushing$29"},
      at = @At(
         value = "INVOKE_ASSIGN",
         target = "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"
      ),
      ordinal = 0
   )
   private Vec3 modify_updateMovementInFluid_Vec3d_0(Vec3 vec3d) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      return gravityDirection == Direction.DOWN ? vec3d : RotationUtil.vecPlayerToWorld(vec3d, gravityDirection);
   }

   @ModifyArg(
      method = {"updateFluidHeightAndDoFluidPushing(Ljava/util/function/Predicate;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
         ordinal = 0
      ),
      index = 0
   )
   private Vec3 modify_updateMovementInFluid_add_0(Vec3 vec3d) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      return gravityDirection == Direction.DOWN ? vec3d : RotationUtil.vecWorldToPlayer(vec3d, gravityDirection);
   }
}
