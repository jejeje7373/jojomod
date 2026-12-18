package com.blockclover.mixin;

import com.blockclover.combat.PlayerFootsteps;
import com.blockclover.npc.CloverPerson;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Entity.class})
abstract class GreatswordStepMixin {
   @Inject(
      method = {"walkingStepSound"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$animatedFootfall(BlockPos pos, BlockState surface, CallbackInfo ci) {
      Entity actor = (Entity)this;
      if (actor instanceof Player p && PlayerFootsteps.grounded(p)) {
         ci.cancel();
      } else if (actor instanceof CloverPerson person && PlayerFootsteps.grounded(person)) {
         ci.cancel();
      }
   }
}
