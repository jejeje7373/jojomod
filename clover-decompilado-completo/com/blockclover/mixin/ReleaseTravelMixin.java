package com.blockclover.mixin;

import com.blockclover.release.ReleaseBoundary;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ServerPlayer.class})
abstract class ReleaseTravelMixin {
   @Inject(
      method = {"teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$checkDestination(TeleportTransition transition, CallbackInfoReturnable<ServerPlayer> cir) {
      if (ReleaseBoundary.blockTeleport((ServerPlayer)this, transition.newLevel(), transition.position(), transition.relatives())) {
         cir.setReturnValue(null);
      }
   }
}
