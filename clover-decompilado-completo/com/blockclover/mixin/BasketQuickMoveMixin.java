package com.blockclover.mixin;

import com.blockclover.farming.CloverFarming;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AbstractContainerMenu.class})
public abstract class BasketQuickMoveMixin {
   @Inject(
      method = {"doClick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$packFarmStack(int index, int button, ContainerInput input, Player player, CallbackInfo ci) {
      if (input == ContainerInput.QUICK_MOVE && (button == 0 || button == 1)) {
         AbstractContainerMenu menu = (AbstractContainerMenu)this;
         if (menu == player.inventoryMenu
            && menu == player.containerMenu
            && menu.getCarried().isEmpty()
            && index >= 0
            && index < menu.slots.size()
            && !player.isSpectator()) {
            if (CloverFarming.quickPack(player, menu.getSlot(index))) {
               ci.cancel();
            }
         }
      }
   }
}
