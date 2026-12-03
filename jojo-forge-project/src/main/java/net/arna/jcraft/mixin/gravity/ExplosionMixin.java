package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({Explosion.class})
public abstract class ExplosionMixin {
   @Redirect(
      method = {"explode"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getEyeY()D"
      )
   )
   private double redirect_collectBlocksAndDamageEntities_getEyeY_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getEyeY() : entity.getEyePosition().y;
   }

   @Redirect(
      method = {"explode"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getX()D"
      )
   )
   private double redirect_collectBlocksAndDamageEntities_getX_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getX() : entity.getEyePosition().x;
   }

   @Redirect(
      method = {"explode"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getZ()D"
      )
   )
   private double redirect_collectBlocksAndDamageEntities_getZ_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getZ() : entity.getEyePosition().z;
   }

   @Redirect(
      method = {"explode"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"
      )
   )
   private Vec3 redirect_collectBlocksAndDamageEntities_getVelocity_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getDeltaMovement() : RotationUtil.vecPlayerToWorld(entity.getDeltaMovement(), gravityDirection);
   }

   @Redirect(
      method = {"explode"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"
      )
   )
   private void redirect_collectBlocksAndDamageEntities_setVelocity_0(Entity entity, Vec3 vec3d) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      if (gravityDirection == Direction.DOWN) {
         entity.setDeltaMovement(vec3d);
      } else {
         entity.setDeltaMovement(RotationUtil.vecWorldToPlayer(vec3d, gravityDirection));
      }
   }
}
