package com.blockclover.mixin;

import com.blockclover.encounter.FightCueOrigin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({Player.class})
abstract class FightAttackCuesMixin {
   @WrapMethod(
      method = {"attack"}
   )
   private void blockclover$attackCues(Entity victim, Operation<Void> original) {
      if (this instanceof ServerPlayer player) {
         FightCueOrigin.run(player, () -> original.call(new Object[]{victim}));
      } else {
         original.call(new Object[]{victim});
      }
   }
}
