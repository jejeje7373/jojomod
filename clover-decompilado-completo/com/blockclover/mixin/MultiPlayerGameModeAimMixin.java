package com.blockclover.mixin;

import com.blockclover.client.camera.CloverShoulderAim;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({MultiPlayerGameMode.class})
abstract class MultiPlayerGameModeAimMixin {
   @Redirect(
      method = {"lambda$useItem$0"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getYRot()F"
      )
   )
   private float blockclover$useYRot(Player player) {
      if (player instanceof LocalPlayer local) {
         CloverShoulderAim.used(local);
         return CloverShoulderAim.useRotation(local)[0];
      } else {
         return player.getYRot();
      }
   }

   @Redirect(
      method = {"lambda$useItem$0"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getXRot()F"
      )
   )
   private float blockclover$useXRot(Player player) {
      return player instanceof LocalPlayer local ? CloverShoulderAim.useRotation(local)[1] : player.getXRot();
   }
}
