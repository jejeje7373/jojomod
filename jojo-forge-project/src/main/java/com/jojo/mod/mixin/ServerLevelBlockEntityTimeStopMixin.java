package com.jojo.mod.mixin;

import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Level.class})
public abstract class ServerLevelBlockEntityTimeStopMixin {
   @Inject(
      method = {"tickBlockEntities"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeServerBlockEntities(CallbackInfo ci) {
      if ((Object)this instanceof ServerLevel level && (TheWorldTimeStopManager.isActive(level) || TuskAct4VTimeStopManager.isActive(level))) {
         ci.cancel();
      }
   }
}
