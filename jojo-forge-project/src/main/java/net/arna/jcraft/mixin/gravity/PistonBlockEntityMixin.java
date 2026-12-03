package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({PistonMovingBlockEntity.class})
public abstract class PistonBlockEntityMixin {
   @Redirect(
      method = {"moveEntityByPiston"},
      at = @At(
         value = "NEW",
         target = "(DDD)Lnet/minecraft/world/phys/Vec3;",
         ordinal = 0
      )
   )
   private static Vec3 redirect_moveEntity_Vec3d_0(double x, double y, double z, Direction direction, Entity entity, double d, Direction direction2) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? new Vec3(x, y, z) : RotationUtil.vecWorldToPlayer(x, y, z, gravityDirection);
   }
}
