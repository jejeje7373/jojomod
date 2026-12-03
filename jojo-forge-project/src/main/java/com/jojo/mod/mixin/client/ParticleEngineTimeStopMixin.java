package com.jojo.mod.mixin.client;

import com.jojo.mod.client.stand.ClientTimeStopState;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ParticleEngine.class})
public abstract class ParticleEngineTimeStopMixin {
   @Inject(
      method = {"tick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeParticles(CallbackInfo ci) {
      if (ClientTimeStopState.isActive()) {
         ci.cancel();
      }
   }

   @ModifyVariable(
      method = {"render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;)V"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0,
      require = 1,
      remap = false
   )
   private float jojo$freezeParticleRenderPartial(float partialTick) {
      return ClientTimeStopState.getFrozenWorldRenderPartialTick(partialTick);
   }
}
