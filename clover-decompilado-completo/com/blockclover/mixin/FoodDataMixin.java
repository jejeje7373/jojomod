package com.blockclover.mixin;

import com.blockclover.config.CloverServerConfig;
import com.blockclover.stats.CloverHealthRecovery;
import com.blockclover.stats.HungerRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({FoodData.class})
public abstract class FoodDataMixin {
   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;isHurt()Z"
      ),
      require = 2
   )
   private boolean blockclover$useFoodHealing(ServerPlayer player) {
      return !CloverHealthRecovery.governs(player) && player.isHurt();
   }

   @ModifyVariable(
      method = {"addExhaustion"},
      at = @At("HEAD"),
      argsOnly = true
   )
   private float blockclover$scaleExhaustion(float amount) {
      return HungerRules.exhaustion(amount, CloverServerConfig.hungerDrainRate());
   }
}
