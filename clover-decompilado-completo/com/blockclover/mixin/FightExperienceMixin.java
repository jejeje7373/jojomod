package com.blockclover.mixin;

import com.blockclover.encounter.FightDrops;
import com.blockclover.encounter.FightGroups;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ExperienceOrb.class})
abstract class FightExperienceMixin {
   @Shadow
   @Nullable
   private Player followingPlayer;

   @Inject(
      method = {"canMerge(Lnet/minecraft/world/entity/ExperienceOrb;II)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void blockclover$separate(ExperienceOrb orb, int id, int value, CallbackInfoReturnable<Boolean> cir) {
      if (!FightDrops.mayMergeOrb(orb)) {
         cir.setReturnValue(false);
      }
   }

   @Inject(
      method = {"playerTouch"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$pickup(Player player, CallbackInfo ci) {
      if (!FightGroups.canInteract(player, (ExperienceOrb)this)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"followNearbyPlayer"},
      at = {@At("HEAD")}
   )
   private void blockclover$reselect(CallbackInfo ci) {
      if (this.followingPlayer != null && !FightGroups.canInteract(this.followingPlayer, (ExperienceOrb)this)) {
         this.followingPlayer = null;
      }
   }
}
