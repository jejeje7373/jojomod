package com.blockclover.mixin;

import com.blockclover.stats.CloverHealthRecovery;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({ServerPlayer.class})
abstract class PeacefulHealthMixin {
   @Redirect(
      method = {"tickRegeneration"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;heal(F)V"
      )
   )
   private void blockclover$usePeacefulHealing(ServerPlayer player, float amount) {
      if (!CloverHealthRecovery.governs(player)) {
         player.heal(amount);
      }
   }
}
