package com.blockclover.mixin;

import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.SoulboundItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AbstractContainerMenu.class})
public abstract class StoredGrimoireMixin {
   @Inject(
      method = {"doClick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$claimStoredEdition(int index, int button, ContainerInput action, Player player, CallbackInfo ci) {
      AbstractContainerMenu menu = (AbstractContainerMenu)this;
      if (player instanceof ServerPlayer owner && SoulboundItems.blockMove(menu, index, button, action, owner)) {
         ci.cancel();
      } else if ((menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu || menu instanceof DispenserMenu)
         && index >= 0
         && index < menu.slots.size()
         && !player.isSpectator()) {
         Slot slot = menu.getSlot(index);
         if (slot.container != player.getInventory() && slot.getItem().getItem() instanceof CloverGrimoireItem) {
            boolean take = (action == ContainerInput.PICKUP && menu.getCarried().isEmpty() || action == ContainerInput.QUICK_MOVE)
               && (button == 0 || button == 1);
            boolean swap = action == ContainerInput.SWAP && (button >= 0 && button < 9 || button == 40);
            if ((take || swap) && slot.mayPickup(player)) {
               ItemStack removed = slot.safeTake(slot.getItem().getCount(), Integer.MAX_VALUE, player);
               if (removed.getItem() instanceof CloverGrimoireItem item) {
                  if (player instanceof ServerPlayer recipient) {
                     CloverPlayerGrimoire.acquire(recipient, item.book());
                  }

                  ci.cancel();
               }
            }
         }
      }
   }
}
