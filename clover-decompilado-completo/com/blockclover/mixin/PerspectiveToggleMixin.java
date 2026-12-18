package com.blockclover.mixin;

import com.blockclover.client.camera.CloverTaskCamera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({Minecraft.class})
abstract class PerspectiveToggleMixin {
   @Redirect(
      method = {"handleKeybinds()V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/CameraType;cycle()Lnet/minecraft/client/CameraType;"
      )
   )
   private CameraType blockclover$togglePerspective(CameraType current) {
      return CloverTaskCamera.togglePerspective(current);
   }
}
