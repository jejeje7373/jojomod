package net.arna.jcraft.client.particle;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.List;
import net.arna.jcraft.client.rendering.handler.SpecialParticleShaderHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class JParticleTextureSheet {
   public static final ParticleRenderType PARTICLE_SHEET_AURA = new ParticleRenderType() {
      public void begin(BufferBuilder builder, TextureManager textureManager) {
         RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
         RenderSystem.depthMask(false);
         RenderSystem.enableDepthTest();
         RenderSystem.enableBlend();
         RenderSystem.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE);
         builder.begin(Mode.QUADS, DefaultVertexFormat.PARTICLE);
      }

      public void end(Tesselator tessellator) {
         tessellator.end();
      }

      @Override
      public String toString() {
         return "PARTICLE_SHEET_AURA";
      }
   };
   public static final ParticleRenderType INVERSION_SHEET = new ParticleRenderType() {
      public void begin(BufferBuilder builder, @NotNull TextureManager textureManager) {
         SpecialParticleShaderHandler.getToInvertBuffer().copyDepthFrom(Minecraft.getInstance().getMainRenderTarget());
         SpecialParticleShaderHandler.getToInvertBuffer().bindWrite(true);
         RenderSystem.disableBlend();
         RenderSystem.enableDepthTest();
         RenderSystem.depthMask(true);
         RenderSystem.setShader(GameRenderer::getParticleShader);
         RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
         builder.begin(Mode.QUADS, DefaultVertexFormat.PARTICLE);
      }

      public void end(Tesselator tessellator) {
         tessellator.end();
         Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
      }

      @Override
      public String toString() {
         return "INVERSION_SHEET";
      }
   };
   public static final ParticleRenderType OVERLAP_SHEET = new ParticleRenderType() {
      public void begin(BufferBuilder builder, @NotNull TextureManager textureManager) {
         SpecialParticleShaderHandler.getOverlapBuffer().bindWrite(true);
         RenderSystem.disableBlend();
         RenderSystem.disableDepthTest();
         RenderSystem.depthMask(false);
         RenderSystem.setShader(GameRenderer::getParticleShader);
         RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
         builder.begin(Mode.QUADS, DefaultVertexFormat.PARTICLE);
      }

      public void end(Tesselator tessellator) {
         tessellator.end();
         Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
      }

      @Override
      public String toString() {
         return "OVERLAP_SHEET";
      }
   };
   public static final List<ParticleRenderType> J_SHEETS = ImmutableList.of(INVERSION_SHEET, OVERLAP_SHEET, PARTICLE_SHEET_AURA);
}
