package com.blockclover.mixin;

import com.blockclover.magic.SoulboundItems;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerGamePacketListenerImpl.class})
abstract class SoulboundCreativeMixin {
   @Shadow
   public ServerPlayer player;

   @Inject(
      method = {"handleSetCreativeModeSlot"},
      cancellable = true,
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/game/ServerboundSetCreativeModeSlotPacket;itemStack()Lnet/minecraft/world/item/ItemStack;"
      )}
   )
   private void blockclover$creativeSlot(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
      InventoryMenu inventory = this.player.inventoryMenu;
      int slot = packet.slotNum();
      if (SoulboundItems.containsBound(packet.itemStack())
         || slot > 0 && slot < inventory.slots.size() && SoulboundItems.containsBound(inventory.getSlot(slot).getItem())) {
         ci.cancel();
         SoulboundItems.refuse(this.player);
         if (inventory != this.player.containerMenu) {
            inventory.sendAllDataToRemote();
         }
      }
   }

   @Inject(
      method = {"tryPickItem"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$creativePick(ItemStack stack, CallbackInfo ci) {
      if (this.player.hasInfiniteMaterials()) {
         Inventory inventory = this.player.getInventory();
         boolean replacesReceipt = inventory.getFreeSlot() < 0
            && inventory.findSlotMatchingItem(stack) < 0
            && SoulboundItems.containsBound(inventory.getItem(inventory.getSuitableHotbarSlot()));
         if (replacesReceipt || SoulboundItems.containsBound(stack)) {
            ci.cancel();
            SoulboundItems.refuse(this.player);
         }
      }
   }
}
