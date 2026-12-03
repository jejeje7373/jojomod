package net.arna.jcraft.client.rendering;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.arna.jcraft.mixin.client.CompositeStateAccessor;
import net.arna.jcraft.mixin.client.RenderTypeStateAccessor;
import net.arna.jcraft.mixin.client.TextureStateShardAccessor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

public class AlphaFadeBufferSource implements MultiBufferSource {
   private final MultiBufferSource delegate;
   private final int alpha;

   public AlphaFadeBufferSource(MultiBufferSource delegate, int alpha) {
      this.delegate = delegate;
      this.alpha = alpha;
   }

   public VertexConsumer getBuffer(RenderType type) {
      ResourceLocation texture = textureOf(type);
      RenderType target = texture != null ? RenderType.entityTranslucent(texture) : type;
      return new AlphaForcingVertexConsumer(this.delegate.getBuffer(target), this.alpha);
   }

   private static ResourceLocation textureOf(RenderType type) {
      if (type instanceof RenderTypeStateAccessor composite) {
         return ((CompositeStateAccessor)(Object)composite.jcraft$callState()).jcraft$getTextureState() instanceof TextureStateShardAccessor texture
            ? texture.jcraft$cutoutTexture().orElse(null)
            : null;
      } else {
         return null;
      }
   }
}
