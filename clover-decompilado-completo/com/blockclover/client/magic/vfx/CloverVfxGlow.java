package com.blockclover.client.magic.vfx;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

final class CloverVfxGlow {
   static final float RADIUS = 0.8F;
   static final long IDLE_NANOS = 90000000000L;
   private static final Vector4f BLACK = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F);
   private static final int PASSES = 6;
   @Nullable
   private TextureTarget mask;
   private final TextureTarget[] levels = new TextureTarget[4];
   @Nullable
   private MappableRingBuffer steps;
   private int stride;
   private long idleSince = Long.MIN_VALUE;

   void draw(RenderTarget main, Consumer<RenderPass> drawBatches, boolean cap) {
      this.idleSince = Long.MIN_VALUE;
      int w = main.width;
      int h = main.height;
      if (w >= 4 && h >= 4 && main.getDepthTextureView() != null) {
         if (this.mask == null || this.mask.width != w || this.mask.height != h) {
            this.free();
            this.mask = new TextureTarget("Block Clover move glow mask", w, h, false, GpuFormat.RGBA8_UNORM);

            for (int i = 0; i < 4; i++) {
               int s = i < 2 ? 2 : 4;
               this.levels[i] = new TextureTarget("Block Clover move glow " + i, Math.max(1, w / s), Math.max(1, h / s), false, GpuFormat.RGBA8_UNORM);
            }
         }

         if (this.steps == null) {
            this.stride = Math.max(16, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment());
            this.steps = new MappableRingBuffer(() -> "Block Clover move glow steps", 130, this.stride * 6);
         }

         CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
         RenderPass pass = encoder.createRenderPass(
            () -> "Block Clover move glow mask", this.mask.getColorTextureView(), Optional.of(BLACK), main.getDepthTextureView(), OptionalDouble.empty()
         );

         try {
            drawBatches.accept(pass);
         } catch (Throwable var20) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var18) {
                  var20.addSuppressed(var18);
               }
            }

            throw var20;
         }

         if (pass != null) {
            pass.close();
         }

         TextureTarget a0 = this.levels[0];
         TextureTarget b0 = this.levels[1];
         TextureTarget a1 = this.levels[2];
         TextureTarget b1 = this.levels[3];
         GpuBuffer buffer = this.steps.currentBuffer();
         MappedView view = buffer.map(false, true);

         try {
            for (int i = 0; i < 6; i++) {
               TextureTarget level = i < 3 ? a0 : a1;
               int axis = i % 3;
               Std140Builder.intoBuffer(view.data().position(i * this.stride))
                  .putVec4(axis == 1 ? 0.8F / level.width : 0.0F, axis == 2 ? 0.8F / level.height : 0.0F, 0.0F, 0.0F);
            }
         } catch (Throwable var21) {
            if (view != null) {
               try {
                  view.close();
               } catch (Throwable var17) {
                  var21.addSuppressed(var17);
               }
            }

            throw var21;
         }

         if (view != null) {
            view.close();
         }

         GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
         this.blur(this.mask, a0, buffer, 0, linear);
         this.blur(a0, b0, buffer, 1, linear);
         this.blur(b0, a0, buffer, 2, linear);
         this.blur(a0, a1, buffer, 3, linear);
         this.blur(a1, b1, buffer, 4, linear);
         this.blur(b1, a1, buffer, 5, linear);
         RenderPass passx = encoder.createRenderPass(() -> "Block Clover move glow", main.getColorTextureView(), Optional.empty());

         try {
            passx.setPipeline(cap ? CloverVfxPipelines.GLOW_COMPOSITE_CAP : CloverVfxPipelines.GLOW_COMPOSITE);
            passx.bindTexture("VfxGlow0", a0.getColorTextureView(), linear);
            passx.bindTexture("VfxGlow1", a1.getColorTextureView(), linear);
            passx.draw(3, 1, 0, 0);
         } catch (Throwable var19) {
            if (passx != null) {
               try {
                  passx.close();
               } catch (Throwable var16) {
                  var19.addSuppressed(var16);
               }
            }

            throw var19;
         }

         if (passx != null) {
            passx.close();
         }

         this.steps.rotate();
      }
   }

   private void blur(TextureTarget from, TextureTarget to, GpuBuffer buffer, int step, GpuSampler sampler) {
      RenderPass pass = RenderSystem.getDevice()
         .createCommandEncoder()
         .createRenderPass(() -> "Block Clover move glow blur", to.getColorTextureView(), Optional.empty());

      try {
         pass.setPipeline(CloverVfxPipelines.BLUR);
         pass.setUniform("VfxBlur", buffer.slice((long)step * this.stride, 16L));
         pass.bindTexture("VfxSource", from.getColorTextureView(), sampler);
         pass.draw(3, 1, 0, 0);
      } catch (Throwable var10) {
         if (pass != null) {
            try {
               pass.close();
            } catch (Throwable var9) {
               var10.addSuppressed(var9);
            }
         }

         throw var10;
      }

      if (pass != null) {
         pass.close();
      }
   }

   void idleFrame() {
      if (this.mask != null) {
         long now = System.nanoTime();
         if (this.idleSince == Long.MIN_VALUE) {
            this.idleSince = now;
         } else if (now - this.idleSince >= 90000000000L) {
            this.free();
         }
      }
   }

   void free() {
      if (this.mask != null) {
         this.mask.destroyBuffers();
         this.mask = null;
      }

      for (int i = 0; i < this.levels.length; i++) {
         if (this.levels[i] != null) {
            this.levels[i].destroyBuffers();
            this.levels[i] = null;
         }
      }

      if (this.steps != null) {
         this.steps.close();
         this.steps = null;
      }

      this.idleSince = Long.MIN_VALUE;
   }
}
