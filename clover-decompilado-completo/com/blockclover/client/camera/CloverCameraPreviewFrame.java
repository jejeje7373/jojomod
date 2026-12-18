package com.blockclover.client.camera;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

final class CloverCameraPreviewFrame {
   private static final RenderPipeline WORLD_RGB = RenderPipeline.builder(new Snippet[]{RenderPipelines.GUI_TEXTURED_SNIPPET})
      .withLocation(BlockClover.id("pipeline/camera_preview"))
      .withFragmentShader(BlockClover.id("core/camera_preview"))
      .build();
   @Nullable
   private GpuTexture copy;
   @Nullable
   private GpuTextureView view;

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(WORLD_RGB);
   }

   void capture() {
      GpuTexture source = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
      if (source != null
         && this.copy != null
         && this.copy.getWidth(0) == source.getWidth(0)
         && this.copy.getHeight(0) == source.getHeight(0)
         && this.copy.getFormat() == source.getFormat()) {
         RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(source, this.copy, 0, 0, 0, 0, 0, source.getWidth(0), source.getHeight(0));
      }
   }

   void draw(GuiGraphicsExtractor g, int x, int y, int width, int height) {
      Minecraft mc = Minecraft.getInstance();
      GpuTexture source = mc.gameRenderer.mainRenderTarget().getColorTexture();
      if (source != null && width > 0 && height > 0) {
         int w = mc.getWindow().getWidth();
         int h = mc.getWindow().getHeight();
         if (w > 0 && h > 0) {
            if (this.copy == null || this.copy.getWidth(0) != w || this.copy.getHeight(0) != h || this.copy.getFormat() != source.getFormat()) {
               this.retire();
               this.copy = RenderSystem.getDevice().createTexture(() -> "Block Clover camera preview", 5, source.getFormat(), w, h, 1, 1);
               this.view = RenderSystem.getDevice().createTextureView(this.copy);
            }

            float aspectRatio = (float)width / height * h / w;
            float halfU = 0.5F * Math.min(1.0F, aspectRatio);
            float halfV = 0.5F * Math.min(1.0F, 1.0F / aspectRatio);
            GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            g.submitGuiElementRenderState(
               new BlitRenderState(
                  WORLD_RGB,
                  TextureSetup.singleTexture(this.view, sampler),
                  new Matrix3x2f(g.pose()),
                  x,
                  y,
                  x + width,
                  y + height,
                  0.5F - halfU,
                  0.5F + halfU,
                  0.5F + halfV,
                  0.5F - halfV,
                  -1,
                  g.peekScissorStack()
               )
            );
         }
      }
   }

   void retire() {
      GpuTexture oldCopy = this.copy;
      GpuTextureView oldView = this.view;
      if (oldCopy != null && oldView != null) {
         RenderSystem.queueFencedTask(() -> {
            oldView.close();
            oldCopy.close();
         });
      }

      this.copy = null;
      this.view = null;
   }
}
