package com.blockclover.mixin;

import com.blockclover.client.ui.battle.BattleMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LocalPlayer.class})
public abstract class LocalPlayerDropMixin {
   @Inject(
      method = {"drop"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$blockDropInBattleMode(boolean fullStack, CallbackInfoReturnable<Boolean> cir) {
      if (BattleMode.blocksInventoryDrop()) {
         cir.setReturnValue(false);
      }
   }
}
