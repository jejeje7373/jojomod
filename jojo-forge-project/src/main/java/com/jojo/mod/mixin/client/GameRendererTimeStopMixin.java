package com.jojo.mod.mixin.client;

import com.jojo.mod.client.stand.ClientTimeStopState;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({GameRenderer.class})
public abstract class GameRendererTimeStopMixin {
   @ModifyVariable(
      method = {"bobHurt(Lcom/mojang/blaze3d/vertex/PoseStack;F)V", "bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0,
      require = 1
   )
   private float jojo$freezeCameraBobPartial(float partialTick) {
      return ClientTimeStopState.getFrozenLocalRenderPartialTick(partialTick);
   }
}
