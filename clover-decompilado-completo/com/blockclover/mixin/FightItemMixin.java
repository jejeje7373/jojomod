package com.blockclover.mixin;

import com.blockclover.encounter.FightDrops;
import com.blockclover.encounter.FightGroups;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ItemEntity.class})
abstract class FightItemMixin {
   @Inject(
      method = {"tryToMerge"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$separate(ItemEntity other, CallbackInfo ci) {
      if (!FightDrops.mayMerge((ItemEntity)this, other)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"playerTouch"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$pickup(Player player, CallbackInfo ci) {
      if (!FightGroups.canInteract(player, (ItemEntity)this)) {
         ci.cancel();
      }
   }
}
