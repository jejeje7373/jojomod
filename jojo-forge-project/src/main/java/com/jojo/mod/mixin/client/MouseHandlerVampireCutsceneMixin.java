package com.jojo.mod.mixin.client;

import com.jojo.mod.client.camera.RaceCutsceneCamera;
import com.jojo.mod.client.camera.VampireBloodsuckingCutsceneCamera;
import com.jojo.mod.client.camera.VampireWeakUltimateCutsceneCamera;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({MouseHandler.class})
public abstract class MouseHandlerVampireCutsceneMixin {
   @Inject(
      method = {"turnPlayer"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$lockVampireCutsceneView(CallbackInfo ci) {
      if (VampireBloodsuckingCutsceneCamera.isActive()
         || VampireWeakUltimateCutsceneCamera.isActive()
         || RaceCutsceneCamera.isActive()) {
         ci.cancel();
      }
   }
}
