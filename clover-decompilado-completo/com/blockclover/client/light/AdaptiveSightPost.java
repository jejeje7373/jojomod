package com.blockclover.client.light;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterOutline;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.GpuQueryPool;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

final class AdaptiveSightPost {
   private static final int UBO_SIZE = 80;
   private static final int TIMER_SLOTS = 8;
   private static final RenderPipeline PIPELINE_RGBA8 = buildPipeline("pipeline/adaptive_sight_post", GpuFormat.RGBA8_UNORM);
   private static final RenderPipeline PIPELINE_RGBA16F = buildPipeline("pipeline/adaptive_sight_post_rgba16f", GpuFormat.RGBA16_FLOAT);
   private static final RenderPipeline PIPELINE_RG11B10F = buildPipeline("pipeline/adaptive_sight_post_rg11b10f", GpuFormat.RG11B10_FLOAT);
   @Nullable
   private static GpuTexture scratchColor;
   @Nullable
   private static GpuTextureView scratchColorView;
   @Nullable
   private static MappableRingBuffer uniforms;
   private static final IrisDhDepthSurface DH_DEPTH = new IrisDhDepthSurface();
   private static boolean disabled;
   private static long passes;
   private static boolean lastFrameUsedDhDepth;
   private static boolean gpuTimingEnabled;
   private static boolean gpuTimingUnavailable;
   @Nullable
   private static GpuQueryPool queryPool;
   private static int timerPairCursor;
   private static boolean[] timerPairPending = new boolean[4];
   private static long gpuSamples;
   private static double gpuTotalMs;
   private static double gpuMaxMs;
   private static double gpuLastMs;

   private static RenderPipeline buildPipeline(String name, GpuFormat format) {
      return RenderPipeline.builder(new Snippet[]{RenderPipelines.POST_PROCESSING_SNIPPET})
         .withLocation(BlockClover.id(name))
         .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
         .withFragmentShader(BlockClover.id("post/adaptive_sight"))
         .withBindGroupLayout(
            BindGroupLayout.builder()
               .withSampler("InSampler")
               .withSampler("MainDepthSampler")
               .withSampler("DhDepthSampler")
               .withUniform("AdaptiveSightPostInfo", UniformType.UNIFORM_BUFFER)
               .build()
         )
         .withColorTargetState(new ColorTargetState(Optional.empty(), format, 15))
         .build();
   }

   private AdaptiveSightPost() {
   }

   static void registerPipelines(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE_RGBA8);
      event.registerPipeline(PIPELINE_RGBA16F);
      event.registerPipeline(PIPELINE_RG11B10F);
   }

   static void onAfterLevel(AfterLevel event) {
      if (!disabled && CharacterOutline.shaderPackInUse() && !CharacterOutline.renderingShadowPass()) {
         float weight = AdaptiveSight.postWeight();
         if (!(weight <= 5.0E-4)) {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            GpuTexture srcColor = main.getColorTexture();
            GpuTextureView dstColorView = main.getColorTextureView();
            GpuTextureView mcDepthView = main.getDepthTextureView();
            if (srcColor != null && dstColorView != null && mcDepthView != null) {
               int w = srcColor.getWidth(0);
               int h = srcColor.getHeight(0);
               if (w > 0 && h > 0) {
                  try {
                     GpuDevice device = RenderSystem.getDevice();
                     ensureScratch(device, srcColor.getFormat(), w, h);
                     if (uniforms == null) {
                        uniforms = new MappableRingBuffer(() -> "Block Clover adaptive sight post", 130, 80);
                     }

                     GpuTextureView dhDepthView = DH_DEPTH.current(w, h);
                     boolean hasDh = dhDepthView != null;
                     lastFrameUsedDhDepth = hasDh;
                     AdaptiveSightRules.CurveParams p = AdaptiveSightRules.POST;
                     AdaptiveSightRules.FogCurve fog = AdaptiveSightRules.PACK_FOG;
                     Minecraft mc = Minecraft.getInstance();
                     Matrix4f lens = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.projectionMatrix;
                     boolean zeroToOne = device.getDeviceInfo().isZZeroToOne();
                     float bias = zeroToOne ? lens.m22() : (lens.m22() - 1.0F) * 0.5F;
                     float scale = zeroToOne ? lens.m32() : lens.m32() * 0.5F;
                     float range = AdaptiveSightRules.farRange(mc.options.getEffectiveRenderDistance());
                     MappedView view = uniforms.currentBuffer().map(false, true);

                     try {
                        Std140Builder.intoBuffer(view.data())
                           .putVec4(weight, hasDh ? 1.0F : 0.0F, 1.0F / range, 0.0F)
                           .putVec4((float)p.amp(), (float)p.toe(), (float)p.knee(), (float)p.satBoost())
                           .putVec4((float)p.satGuardLo(), (float)p.satGuardHi(), (float)p.maxGainPerUnit(), 0.0F)
                           .putVec4(1.0F / lens.m00(), 1.0F / lens.m11(), bias, scale)
                           .putVec4((float)fog.nearFloor(), (float)fog.farFloor(), (float)fog.farPeak(), (float)fog.pivot());
                     } catch (Throwable var29) {
                        if (view != null) {
                           try {
                              view.close();
                           } catch (Throwable var27) {
                              var29.addSuppressed(var27);
                           }
                        }

                        throw var29;
                     }

                     if (view != null) {
                        view.close();
                     }

                     CommandEncoder encoder = device.createCommandEncoder();
                     int timerPair = -1;
                     if (gpuTimingEnabled && !gpuTimingUnavailable) {
                        pollTimerPool(device);
                        if (queryPool != null) {
                           timerPair = timerPairCursor;
                           timerPairCursor = (timerPairCursor + 1) % 4;
                           encoder.writeTimestamp(queryPool, timerPair * 2);
                        }
                     }

                     encoder.copyTextureToTexture(srcColor, scratchColor, 0, 0, 0, 0, 0, w, h);

                     RenderPipeline pipeline = switch (srcColor.getFormat()) {
                        case RGBA16_FLOAT -> PIPELINE_RGBA16F;
                        case RG11B10_FLOAT -> PIPELINE_RG11B10F;
                        default -> PIPELINE_RGBA8;
                     };
                     GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
                     RenderPass pass = encoder.createRenderPass(
                        () -> "Block Clover adaptive sight post", dstColorView, Optional.empty(), null, OptionalDouble.empty()
                     );

                     try {
                        pass.setPipeline(pipeline);
                        RenderSystem.bindDefaultUniforms(pass);
                        pass.setUniform("AdaptiveSightPostInfo", uniforms.currentBuffer());
                        pass.bindTexture("InSampler", scratchColorView, nearest);
                        pass.bindTexture("MainDepthSampler", mcDepthView, nearest);
                        pass.bindTexture("DhDepthSampler", hasDh ? dhDepthView : mcDepthView, nearest);
                        pass.draw(3, 1, 0, 0);
                     } catch (Throwable var28) {
                        if (pass != null) {
                           try {
                              pass.close();
                           } catch (Throwable var26) {
                              var28.addSuppressed(var26);
                           }
                        }

                        throw var28;
                     }

                     if (pass != null) {
                        pass.close();
                     }

                     if (timerPair >= 0 && queryPool != null) {
                        encoder.writeTimestamp(queryPool, timerPair * 2 + 1);
                        timerPairPending[timerPair] = true;
                     }

                     uniforms.rotate();
                     passes++;
                  } catch (RuntimeException var30) {
                     disabled = true;
                     BlockClover.LOGGER.error("Adaptive Sight: shaderpack post-pass failed; falling back to untouched shader output", var30);
                  }
               }
            }
         }
      }
   }

   private static void ensureScratch(GpuDevice device, GpuFormat format, int w, int h) {
      if (scratchColor == null || scratchColor.getWidth(0) != w || scratchColor.getHeight(0) != h || scratchColor.getFormat() != format) {
         retireScratch();
         scratchColor = device.createTexture(() -> "Block Clover adaptive sight scratch", 5, format, w, h, 1, 1);
         scratchColorView = device.createTextureView(scratchColor);
      }
   }

   private static void retireScratch() {
      GpuTexture oldTex = scratchColor;
      GpuTextureView oldView = scratchColorView;
      if (oldTex != null || oldView != null) {
         RenderSystem.queueFencedTask(() -> {
            if (oldView != null) {
               oldView.close();
            }

            if (oldTex != null) {
               oldTex.close();
            }
         });
      }

      scratchColor = null;
      scratchColorView = null;
   }

   private static void pollTimerPool(GpuDevice device) {
      if (queryPool == null) {
         try {
            queryPool = device.createTimestampQueryPool(8);
         } catch (Throwable var8) {
            gpuTimingUnavailable = true;
            BlockClover.LOGGER.info("Adaptive Sight: GPU timestamp queries unavailable ({})", var8.getClass().getSimpleName());
            return;
         }
      }

      for (int i = 0; i < timerPairPending.length; i++) {
         if (timerPairPending[i]) {
            OptionalLong start = queryPool.getValue(i * 2);
            OptionalLong end = queryPool.getValue(i * 2 + 1);
            if (start.isPresent() && end.isPresent()) {
               timerPairPending[i] = false;
               long delta = end.getAsLong() - start.getAsLong();
               if (delta >= 0L && delta < 500000000L) {
                  double ms = delta / 1000000.0;
                  gpuLastMs = ms;
                  gpuTotalMs += ms;
                  if (ms > gpuMaxMs) {
                     gpuMaxMs = ms;
                  }

                  gpuSamples++;
               }
            }
         }
      }
   }

   static void setGpuTimingEnabled(boolean enabled) {
      gpuTimingEnabled = enabled;
      if (enabled) {
         gpuSamples = 0L;
         gpuTotalMs = 0.0;
         gpuMaxMs = 0.0;
         gpuLastMs = 0.0;
      }
   }

   static AdaptiveSightPost.GpuTiming gpuTiming() {
      double mean = gpuSamples > 0L ? gpuTotalMs / gpuSamples : 0.0;
      return new AdaptiveSightPost.GpuTiming(gpuSamples, mean, gpuMaxMs, gpuLastMs, !gpuTimingUnavailable);
   }

   static void free() {
      retireScratch();
      DH_DEPTH.close();
      if (uniforms != null) {
         MappableRingBuffer old = uniforms;
         RenderSystem.queueFencedTask(old::close);
         uniforms = null;
      }

      if (queryPool != null) {
         GpuQueryPool old = queryPool;
         RenderSystem.queueFencedTask(old::close);
         queryPool = null;
      }

      timerPairPending = new boolean[4];
      timerPairCursor = 0;
      disabled = false;
   }

   static long passes() {
      return passes;
   }

   static boolean lastFrameUsedDhDepth() {
      return lastFrameUsedDhDepth;
   }

   static boolean disabled() {
      return disabled;
   }

   record GpuTiming(long samples, double meanMs, double maxMs, double lastMs, boolean available) {
   }
}
