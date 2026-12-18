package com.blockclover.mixin;

import com.blockclover.magic.SoulboundItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Inventory.class})
public abstract class GrimoireAcquisitionMixin {
   @Shadow
   @Final
   public Player player;

   @Inject(
      method = {"add(ILnet/minecraft/world/item/ItemStack;)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$receiveGrimoire(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> result) {
      if (this.player instanceof ServerPlayer recipient && SoulboundItems.claim(recipient, stack)) {
         result.setReturnValue(true);
      }
   }
}
