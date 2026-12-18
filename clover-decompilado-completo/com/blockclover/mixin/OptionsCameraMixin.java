package com.blockclover.mixin;

import net.minecraft.client.CameraType;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Options.class})
abstract class OptionsCameraMixin {
   @Shadow
   private CameraType cameraType;

   @Inject(
      method = {"<init>(Lnet/minecraft/client/Minecraft;Ljava/io/File;)V"},
      at = {@At("TAIL")}
   )
   private void blockclover$defaultThirdPerson(CallbackInfo ci) {
      this.cameraType = CameraType.THIRD_PERSON_BACK;
   }
}
