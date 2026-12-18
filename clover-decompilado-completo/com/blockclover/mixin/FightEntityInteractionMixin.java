package com.blockclover.mixin;

import com.blockclover.encounter.FightGroups;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Player.class})
abstract class FightEntityInteractionMixin {
   @Inject(
      method = {"interactOn"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$encounterInteraction(Entity target, InteractionHand hand, Vec3 hit, CallbackInfoReturnable<InteractionResult> result) {
      if (this instanceof ServerPlayer viewer && !FightGroups.canReceive(viewer, target)) {
         result.setReturnValue(InteractionResult.FAIL);
      }
   }
}
