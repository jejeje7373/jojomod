package net.arna.jcraft.client.rendering.handler;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.rendering.api.PostEffect;
import net.arna.jcraft.client.rendering.api.callbacks.PostShaderRenderCallback;

public class SpecialParticleShaderHandler implements PostShaderRenderCallback {
   public static final SpecialParticleShaderHandler INSTANCE = new SpecialParticleShaderHandler();
   private static final PostEffect INVERSION_SHADER = new PostEffect(
      JCraft.id("shaders/post/inversion.json"), effect -> SpecialParticleShaderHandler.toInvertBuffer = effect.getRenderTarget("to_invert")
   );
   private static final PostEffect OVERLAP_SHADER = new PostEffect(
      JCraft.id("shaders/post/overlap.json"), effect -> SpecialParticleShaderHandler.overlapBuffer = effect.getRenderTarget("overlap")
   );
   private static RenderTarget toInvertBuffer;
   private static RenderTarget overlapBuffer;

   private SpecialParticleShaderHandler() {
   }

   @Override
   public void renderEffect(float tickDelta) {
      INVERSION_SHADER.render(tickDelta);
      toInvertBuffer.clear(true);
      OVERLAP_SHADER.render(tickDelta);
      overlapBuffer.clear(true);
   }

   public void init() {
      PostShaderRenderCallback.EVENT.register(this);
   }

   public static RenderTarget getToInvertBuffer() {
      return toInvertBuffer;
   }

   public static RenderTarget getOverlapBuffer() {
      return overlapBuffer;
   }
}
