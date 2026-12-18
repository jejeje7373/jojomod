package com.blockclover.mixin;

import com.blockclover.combat.CloverLuckCombat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({LivingEntity.class})
abstract class LuckBootsMovementMixin {
   @Redirect(
      method = {"handleRelativeFrictionAndCalculateMovement(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"
      )
   )
   private void blockclover$luckBootsDirectionalSpeed(LivingEntity self, float speed, Vec3 travelVector) {
      double mult = CloverLuckCombat.bootsDirectionalMultiplier(self, travelVector.x, travelVector.z);
      self.moveRelative((float)(speed * mult), travelVector);
   }
}
