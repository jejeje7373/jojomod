package com.blockclover.mixin;

import com.blockclover.performance.CloverPerformance;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({MinecraftServer.class})
abstract class ServerPerformanceMixin {
   @Inject(
      method = {"processPacketsAndTick"},
      at = {@At("HEAD")}
   )
   private void blockclover$startTick(boolean sprinting, CallbackInfo ci) {
      CloverPerformance.beginTick();
   }

   @Inject(
      method = {"processPacketsAndTick"},
      at = {@At("RETURN")}
   )
   private void blockclover$finishTick(boolean sprinting, CallbackInfo ci) {
      CloverPerformance.endTick();
   }
}
