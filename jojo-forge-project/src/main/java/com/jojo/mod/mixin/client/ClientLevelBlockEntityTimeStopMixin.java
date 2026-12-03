package com.jojo.mod.mixin.client;

import com.jojo.mod.client.stand.ClientTimeStopState;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Level.class})
public abstract class ClientLevelBlockEntityTimeStopMixin {
   @Inject(
      method = {"tickBlockEntities"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeClientBlockEntities(CallbackInfo ci) {
      if (((Level)(Object)this).isClientSide() && ClientTimeStopState.isActive()) {
         ci.cancel();
      }
   }
}
