package com.blockclover.mixin;

import com.blockclover.combat.DiscontinuousMovement;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Entity.class})
abstract class DiscontinuousMovementMixin implements DiscontinuousMovement {
   @Unique
   private int blockclover$movementRevision;

   @Override
   public int blockclover$movementRevision() {
      if (this.blockclover$movementRevision == 0) {
         this.blockclover$movementRevision = 1;
      }

      return this.blockclover$movementRevision;
   }

   @Inject(
      method = {"snapTo(DDDFF)V", "teleportSetPosition(Lnet/minecraft/world/entity/PositionMoveRotation;Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V"},
      at = {@At("RETURN")}
   )
   private void blockclover$resetSweep(CallbackInfo ci) {
      if (this.blockclover$movementRevision != 0) {
         this.blockclover$movementRevision++;
      }
   }
}
