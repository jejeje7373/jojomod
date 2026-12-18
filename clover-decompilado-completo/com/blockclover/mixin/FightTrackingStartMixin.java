package com.blockclover.mixin;

import com.blockclover.encounter.FightGroups;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   targets = {"net.minecraft.server.level.ServerLevel$EntityCallbacks"}
)
abstract class FightTrackingStartMixin {
   @Inject(
      method = {"onTrackingStart(Lnet/minecraft/world/entity/Entity;)V"},
      at = {@At("TAIL")}
   )
   private void blockclover$trackingStarted(Entity entity, CallbackInfo ci) {
      FightGroups.trackingStarted(entity);
   }
}
