package com.blockclover.mixin;

import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Errands;
import java.util.function.Supplier;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AbstractContainerMenu.class})
public abstract class QuestInventoryMenuMixin {
   @Shadow
   @Final
   public NonNullList<Slot> slots;
   @Shadow
   @Final
   private NonNullList<ItemStack> lastSlots;
   @Unique
   private boolean blockclover$goodsTouched;
   @Unique
   @Nullable
   private ServerPlayer blockclover$goodsOwner;

   @Inject(
      method = {"triggerSlotListeners"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/core/NonNullList;set(ILjava/lang/Object;)Ljava/lang/Object;"
      )}
   )
   private void blockclover$onSlotChanged(int slotIndex, ItemStack current, Supplier<ItemStack> currentCopy, CallbackInfo ci) {
      Slot slot = (Slot)this.slots.get(slotIndex);
      if (slot.container instanceof Inventory inv && inv.player instanceof ServerPlayer serverPlayer) {
         ItemStack previous = (ItemStack)this.lastSlots.get(slotIndex);
         if (Errands.isTrackedGood(previous) || Errands.isTrackedGood(current)) {
            this.blockclover$goodsTouched = true;
            this.blockclover$goodsOwner = serverPlayer;
         }
      }
   }

   @Inject(
      method = {"doClick"},
      at = {@At("HEAD")}
   )
   private void blockclover$onOffhandSwap(int slotIndex, int buttonNum, ContainerInput containerInput, Player player, CallbackInfo ci) {
      if (containerInput == ContainerInput.SWAP
         && buttonNum == 40
         && player instanceof ServerPlayer serverPlayer
         && slotIndex >= 0
         && slotIndex < this.slots.size()
         && (Errands.isTrackedGood(serverPlayer.getOffhandItem()) || Errands.isTrackedGood(((Slot)this.slots.get(slotIndex)).getItem()))) {
         this.blockclover$goodsTouched = true;
         this.blockclover$goodsOwner = serverPlayer;
      }
   }

   @Inject(
      method = {"broadcastChanges", "broadcastFullState"},
      at = {@At("RETURN")}
   )
   private void blockclover$flushGoodsAfterBroadcast(CallbackInfo ci) {
      if (this.blockclover$goodsTouched) {
         ServerPlayer owner = this.blockclover$goodsOwner;
         this.blockclover$goodsTouched = false;
         this.blockclover$goodsOwner = null;
         if (owner != null) {
            QuestService.goodsChanged(owner);
         }
      }
   }
}
