package com.blockclover.client.encounter;

import com.blockclover.BlockClover;
import com.blockclover.client.ceremony.CeremonyPortraits;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

final class GhostWorldRenderer {
   private static final RenderPipeline COMPOSITE = RenderPipeline.builder(new Snippet[]{RenderPipelines.POST_PROCESSING_SNIPPET})
      .withLocation(BlockClover.id("pipeline/encounter_ghost"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("post/encounter_ghost"))
      .withBindGroupLayout(
         BindGroupLayout.builder()
            .withSampler("GhostMask")
            .withSampler("GhostDepth")
            .withSampler("SceneDepth")
            .withUniform("GhostComposite", UniformType.UNIFORM_BUFFER)
            .build()
      )
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7))
      .build();
   private static TextureTarget mask;
   private static DynamicUniformStorage<GhostWorldRenderer.Pass> uniforms;
   private final RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
   private final FightPresentation.GhostStyle style;
   private final Matrix4fc clip;
   private final Matrix4fc lens;
   private final Vector3f tint;
   private final Vector3f rim;
   private final Vector3f glow;
   private final List<GhostWorldRenderer.Pass> draws = new ArrayList<>();

   GhostWorldRenderer(FightPresentation.GhostStyle style, Matrix4fc clip, Matrix4fc lens) {
      this.style = style;
      this.clip = clip;
      this.lens = lens;
      this.tint = FightPresentation.rgb(style.tint());
      this.rim = FightPresentation.rgb(style.rim().color());
      this.glow = FightPresentation.rgb(style.glow().color());
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(COMPOSITE);
   }

   GhostWorldRenderer.Pass prepare(float x, float y, float z, float scale, float bodyAlpha, float fillLight, float rimEdge, float rimLight, float glowLight) {
      if (this.draws.size() >= 65535) {
         return null;
      } else {
         float modelPixel = scale / 16.0F;
         float depth = Math.max(0.1F, this.clip.transform(new Vector4f(x, y + scale * 0.9F, z, 1.0F)).w);
         float pixelsPerBlock = Math.abs(this.lens.m11()) * this.main.height / (2.0F * depth);
         float rimWidth = Math.clamp(this.style.rim().widthModelPx() * modelPixel * pixelsPerBlock, 1.25F, Math.max(1.25F, this.main.height / 90.0F));
         float glowWidth = Math.clamp(this.style.glow().widthModelPx() * modelPixel * pixelsPerBlock, 2.5F, Math.max(2.5F, this.main.height / 30.0F));
         GhostWorldRenderer.Bounds bounds = this.bounds(x, y, z, scale, (int)Math.ceil(glowWidth) + 2);
         return bounds == null
            ? null
            : new GhostWorldRenderer.Pass(bounds, modelPixel, rimWidth, glowWidth, bodyAlpha, fillLight, rimEdge, rimLight, glowLight);
      }
   }

   void add(GhostWorldRenderer.Pass pass) {
      this.draws.add(pass);
   }

   @Nullable
   private GhostWorldRenderer.Bounds bounds(float x, float y, float z, float scale, int pad) {
      float left = Float.POSITIVE_INFINITY;
      float right = Float.NEGATIVE_INFINITY;
      float bottom = Float.POSITIVE_INFINITY;
      float top = Float.NEGATIVE_INFINITY;
      int inFront = 0;
      Vector4f p = new Vector4f();

      for (int i = 0; i < 8; i++) {
         p.set(x + ((i & 1) == 0 ? -1.6F : 1.6F) * scale, y + ((i & 2) == 0 ? -0.1F : 2.8F * scale), z + ((i & 4) == 0 ? -1.6F : 1.6F) * scale, 1.0F);
         this.clip.transform(p);
         if (!(p.w <= 0.05F)) {
            inFront++;
            float sx = (0.5F * p.x / p.w + 0.5F) * this.main.width;
            float sy = (0.5F * p.y / p.w + 0.5F) * this.main.height;
            left = Math.min(left, sx);
            right = Math.max(right, sx);
            bottom = Math.min(bottom, sy);
            top = Math.max(top, sy);
         }
      }

      if (inFront == 0) {
         return null;
      } else if (inFront < 8) {
         return new GhostWorldRenderer.Bounds(0, 0, this.main.width, this.main.height);
      } else {
         int x0 = Math.max(0, (int)Math.floor(left) - pad);
         int x1 = Math.min(this.main.width, (int)Math.ceil(right) + pad);
         int y0 = Math.max(0, (int)Math.floor(bottom) - pad);
         int y1 = Math.min(this.main.height, (int)Math.ceil(top) + pad);
         return x0 < x1 && y0 < y1 ? new GhostWorldRenderer.Bounds(x0, y0, x1 - x0, y1 - y0) : null;
      }
   }

   void draw(CeremonyPortraits portraits) {
      if (!this.draws.isEmpty() && this.main.getColorTextureView() != null && this.main.getDepthTextureView() != null) {
         if (mask == null) {
            mask = new TextureTarget("Personal encounter ghosts", this.main.width, this.main.height, true, GpuFormat.RGBA8_UNORM);
         } else if (mask.width != this.main.width || mask.height != this.main.height) {
            mask.resize(this.main.width, this.main.height);
         }

         portraits.drawGhostMask(mask);
         if (uniforms == null) {
            uniforms = new DynamicUniformStorage("Ghost composite", 80, 16);
         }

         GpuBufferSlice[] slices = uniforms.writeUniforms(this.draws.toArray(GhostWorldRenderer.Pass[]::new));
         GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
         GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

         try {
            RenderPass pass = RenderSystem.getDevice()
               .createCommandEncoder()
               .createRenderPass(() -> "Personal encounter ghosts", this.main.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty());

            try {
               pass.setPipeline(COMPOSITE);
               RenderSystem.bindDefaultUniforms(pass);
               pass.bindTexture("GhostMask", mask.getColorTextureView(), linear);
               pass.bindTexture("GhostDepth", mask.getDepthTextureView(), nearest);
               pass.bindTexture("SceneDepth", this.main.getDepthTextureView(), nearest);

               for (int i = 0; i < this.draws.size(); i++) {
                  GhostWorldRenderer.Bounds rect = this.draws.get(i).bounds;
                  pass.enableScissor(rect.x, rect.y, rect.width, rect.height);
                  pass.setUniform("GhostComposite", slices[i]);
                  pass.draw(3, 1, 0, 0);
               }
            } catch (Throwable var13) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var12) {
                     var13.addSuppressed(var12);
                  }
               }

               throw var13;
            }

            if (pass != null) {
               pass.close();
            }
         } finally {
            uniforms.endFrame();
         }
      }
   }

   static void close() {
      if (mask != null) {
         mask.destroyBuffers();
      }

      if (uniforms != null) {
         uniforms.close();
      }

      mask = null;
      uniforms = null;
   }

   record Bounds(int x, int y, int width, int height) {
   }

   final class Pass implements DynamicUniform {
      final GhostWorldRenderer.Bounds bounds;
      final int tag;
      final float modelPixel;
      final float rimWidth;
      final float glowWidth;
      final float bodyAlpha;
      final float fillLight;
      final float rimAlpha;
      final float rimLight;
      final float glowAlpha;

      Pass(
         GhostWorldRenderer.Bounds bounds,
         float modelPixel,
         float rimWidth,
         float glowWidth,
         float bodyAlpha,
         float fillLight,
         float rimEdge,
         float rimLight,
         float glowLight
      ) {
         Objects.requireNonNull(GhostWorldRenderer.this);
         super();
         this.bounds = bounds;
         this.tag = GhostWorldRenderer.this.draws.size() + 1;
         this.modelPixel = modelPixel;
         this.rimWidth = rimWidth;
         this.glowWidth = glowWidth;
         this.bodyAlpha = bodyAlpha;
         this.fillLight = fillLight;
         this.rimAlpha = GhostWorldRenderer.this.style.rim().alpha() * rimEdge;
         this.rimLight = rimLight;
         this.glowAlpha = GhostWorldRenderer.this.style.glow().alpha() * glowLight;
      }

      public void write(ByteBuffer bytes) {
         Std140Builder.intoBuffer(bytes)
            .putVec4(
               GhostWorldRenderer.this.tint.x * this.fillLight,
               GhostWorldRenderer.this.tint.y * this.fillLight,
               GhostWorldRenderer.this.tint.z * this.fillLight,
               this.bodyAlpha
            )
            .putVec4(
               GhostWorldRenderer.this.rim.x * this.rimLight,
               GhostWorldRenderer.this.rim.y * this.rimLight,
               GhostWorldRenderer.this.rim.z * this.rimLight,
               this.rimAlpha
            )
            .putVec4(GhostWorldRenderer.this.glow.x, GhostWorldRenderer.this.glow.y, GhostWorldRenderer.this.glow.z, this.glowAlpha)
            .putVec4(this.rimWidth, this.glowWidth, 4.0F * this.modelPixel, GhostWorldRenderer.this.draws.size() == 1 ? 1.0F : 0.0F)
            .putVec4(
               GhostWorldRenderer.this.lens.m22(),
               GhostWorldRenderer.this.lens.m32(),
               RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1.0F : 0.0F,
               this.tag
            );
      }
   }
}
