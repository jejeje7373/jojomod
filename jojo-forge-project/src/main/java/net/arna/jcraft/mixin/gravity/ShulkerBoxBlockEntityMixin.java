package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({ShulkerBoxBlockEntity.class})
public abstract class ShulkerBoxBlockEntityMixin {
   @Redirect(
      method = {"moveCollidedEntities"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
      )
   )
   private void redirect_pushEntities_move_0(Entity entity, MoverType movementType, Vec3 vec3d) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection == Direction.DOWN) {
         entity.move(movementType, vec3d);
      } else {
         entity.move(movementType, RotationUtil.vecWorldToPlayer(vec3d, gravityDirection));
      }
   }
}
