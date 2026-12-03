package net.arna.jcraft.mixin.client.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.At.Shift;

@Mixin({ItemPickupParticle.class})
public abstract class ItemPickupParticleMixin {
   @Shadow
   @Final
   private Entity target;

   @ModifyVariable(
      method = {"render"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getX()D",
         ordinal = 1,
         shift = Shift.BEFORE
      ),
      ordinal = 0
   )
   private double modify_buildGeometry_double_0(double value) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.target);
      return gravityDirection == Direction.DOWN ? value : value + RotationUtil.vecPlayerToWorld(0.0, 0.5, 0.0, gravityDirection).x;
   }

   @ModifyVariable(
      method = {"render"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getX()D",
         ordinal = 1,
         shift = Shift.BEFORE
      ),
      ordinal = 1
   )
   private double modify_buildGeometry_double_1(double value) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.target);
      return gravityDirection == Direction.DOWN ? value : value - 0.5 + RotationUtil.vecPlayerToWorld(0.0, 0.5, 0.0, gravityDirection).y;
   }

   @ModifyVariable(
      method = {"render"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getX()D",
         ordinal = 1,
         shift = Shift.BEFORE
      ),
      ordinal = 2
   )
   private double modify_buildGeometry_double_2(double value) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.target);
      return gravityDirection == Direction.DOWN ? value : value + RotationUtil.vecPlayerToWorld(0.0, 0.5, 0.0, gravityDirection).z;
   }
}
