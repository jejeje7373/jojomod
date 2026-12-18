package com.blockclover.mixin;

import com.blockclover.stats.HealthCombatActivity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Mob.class})
abstract class MobCombatTargetMixin {
   @Inject(
      method = {"serverAiStep"},
      at = {@At("TAIL")}
   )
   private void blockclover$recordPursuit(CallbackInfo ci) {
      if (((Mob)this).getTarget() instanceof ServerPlayer target && target.isAlive()) {
         HealthCombatActivity.pursued(target);
      }
   }
}
