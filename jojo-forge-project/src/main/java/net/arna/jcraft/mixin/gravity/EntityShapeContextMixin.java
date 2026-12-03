package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({EntityCollisionContext.class})
public abstract class EntityShapeContextMixin {
   @Shadow
   @Final
   private Entity entity;
   @Shadow
   @Final
   private double entityBottom;

   @Redirect(
      method = {"<init>(Lnet/minecraft/world/entity/Entity;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getY()D"
      )
   )
   private static double redirect_init_getY_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getY() : RotationUtil.boxWorldToPlayer(entity.getBoundingBox(), gravityDirection).minY;
   }

   @Inject(
      method = {"isAbove"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void inject_isAbove(VoxelShape shape, BlockPos pos, boolean defaultValue, CallbackInfoReturnable<Boolean> cir) {
      if (this.entity != null) {
         Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.entity);
         if (gravityDirection != Direction.DOWN) {
            cir.setReturnValue(
               this.entityBottom
                  > RotationUtil.boxWorldToPlayer(new AABB(pos), gravityDirection).minY
                     + RotationUtil.boxWorldToPlayer(shape.bounds().inflate(-9.999999747378752E-6), gravityDirection).maxX
            );
         }
      }
   }
}
