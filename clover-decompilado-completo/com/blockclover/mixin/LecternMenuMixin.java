package com.blockclover.mixin;

import com.blockclover.worldgen.rules.HageRuleEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LecternMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LecternMenu.class})
public abstract class LecternMenuMixin {
   @Inject(
      method = {"clickMenuButton"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$keepHageBook(Player player, int buttonId, CallbackInfoReturnable<Boolean> cir) {
      if (buttonId == 3 && HageRuleEvents.ruled(player)) {
         cir.setReturnValue(false);
      }
   }
}
