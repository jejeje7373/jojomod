package com.blockclover.client.light;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

final class AdaptiveSightLightmap {
   private static final int LIGHTMAP_UBO_SIZE = new Std140SizeCalculator()
      .putFloat()
      .putFloat()
      .putFloat()
      .putFloat()
      .putFloat()
      .putFloat()
      .putVec3()
      .putVec3()
      .putVec3()
      .putVec3()
      .get();
   private static final int ADAPTIVE_UBO_SIZE = 32;
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[]{RenderPipelines.POST_PROCESSING_SNIPPET})
      .withLocation(BlockClover.id("pipeline/adaptive_lightmap"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("core/adaptive_lightmap"))
      .withBindGroupLayout(
         BindGroupLayout.builder()
            .withUniform("LightmapInfo", UniformType.UNIFORM_BUFFER)
            .withUniform("AdaptiveSightLightmapInfo", UniformType.UNIFORM_BUFFER)
            .build()
      )
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 15))
      .build();
   @Nullable
   private static MappableRingBuffer lightmapUbo;
   @Nullable
   private static MappableRingBuffer adaptiveUbo;
   private static boolean disabled;
   private static long passes;
   private static boolean hasSnapshot;
   private static float skyFactor;
   private static float blockFactor;
   private static float nightVisionFactor;
   private static float darknessScale;
   private static float bossDarkening;
   private static float brightness;
   private static final Vector3f BLOCK_LIGHT_TINT = new Vector3f(1.0F, 1.0F, 1.0F);
   private static final Vector3f SKY_LIGHT_COLOR = new Vector3f(1.0F, 1.0F, 1.0F);
   private static final Vector3f AMBIENT_COLOR = new Vector3f(0.0F, 0.0F, 0.0F);
   private static final Vector3f NIGHT_VISION_COLOR = new Vector3f(1.0F, 1.0F, 1.0F);
   private static float lastAppliedWeight = 0.0F;

   private AdaptiveSightLightmap() {
   }

   static void registerPipelines(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE);
   }

   static void onLightmapRendered(LightmapRenderState state, GpuTextureView targetView, float weight) {
      if (!disabled) {
         if (state.needsUpdate) {
            skyFactor = state.skyFactor;
            blockFactor = state.blockFactor;
            nightVisionFactor = state.nightVisionEffectIntensity;
            darknessScale = state.darknessEffectScale;
            bossDarkening = state.bossOverlayWorldDarkening;
            brightness = state.brightness;
            BLOCK_LIGHT_TINT.set(state.blockLightTint);
            SKY_LIGHT_COLOR.set(state.skyLightColor);
            AMBIENT_COLOR.set(state.ambientColor);
            NIGHT_VISION_COLOR.set(state.nightVisionColor);
            hasSnapshot = true;
         }

         if (hasSnapshot) {
            boolean active = weight > 5.0E-4;
            if (!active) {
               if (state.needsUpdate) {
                  lastAppliedWeight = 0.0F;
               } else if (!(lastAppliedWeight <= 1.0E-4F)) {
                  renderPass(targetView, 0.0F);
                  lastAppliedWeight = 0.0F;
               }
            } else if (state.needsUpdate || !(Math.abs(weight - lastAppliedWeight) <= 1.0E-4F)) {
               renderPass(targetView, weight);
               lastAppliedWeight = weight;
            }
         }
      }
   }

   private static void renderPass(GpuTextureView targetView, float weight) {
      try {
         if (lightmapUbo == null) {
            lightmapUbo = new MappableRingBuffer(() -> "Block Clover adaptive lightmap info", 130, LIGHTMAP_UBO_SIZE);
         }

         if (adaptiveUbo == null) {
            adaptiveUbo = new MappableRingBuffer(() -> "Block Clover adaptive lightmap curve", 130, 32);
         }

         MappedView view = lightmapUbo.currentBuffer().map(false, true);

         try {
            Std140Builder.intoBuffer(view.data())
               .putFloat(skyFactor)
               .putFloat(blockFactor)
               .putFloat(nightVisionFactor)
               .putFloat(darknessScale)
               .putFloat(bossDarkening)
               .putFloat(brightness)
               .putVec3(BLOCK_LIGHT_TINT)
               .putVec3(SKY_LIGHT_COLOR)
               .putVec3(AMBIENT_COLOR)
               .putVec3(NIGHT_VISION_COLOR);
         } catch (Throwable var11) {
            if (view != null) {
               try {
                  view.close();
               } catch (Throwable var8) {
                  var11.addSuppressed(var8);
               }
            }

            throw var11;
         }

         if (view != null) {
            view.close();
         }

         AdaptiveSightRules.CurveParams p = AdaptiveSightRules.LIGHTMAP;
         MappedView viewx = adaptiveUbo.currentBuffer().map(false, true);

         try {
            Std140Builder.intoBuffer(viewx.data())
               .putVec4((float)p.amp(), weight, (float)p.knee(), (float)p.satBoost())
               .putVec4((float)p.satGuardLo(), (float)p.satGuardHi(), (float)p.maxGainPerUnit(), (float)p.toe());
         } catch (Throwable var10) {
            if (viewx != null) {
               try {
                  viewx.close();
               } catch (Throwable var7) {
                  var10.addSuppressed(var7);
               }
            }

            throw var10;
         }

         if (viewx != null) {
            viewx.close();
         }

         RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Block Clover adaptive lightmap", targetView, Optional.empty(), null, OptionalDouble.empty());

         try {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("LightmapInfo", lightmapUbo.currentBuffer());
            pass.setUniform("AdaptiveSightLightmapInfo", adaptiveUbo.currentBuffer());
            pass.draw(3, 1, 0, 0);
         } catch (Throwable var9) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var6) {
                  var9.addSuppressed(var6);
               }
            }

            throw var9;
         }

         if (pass != null) {
            pass.close();
         }

         lightmapUbo.rotate();
         adaptiveUbo.rotate();
         passes++;
      } catch (RuntimeException var12) {
         disabled = true;
         BlockClover.LOGGER.error("Adaptive Sight: Plain lightmap pass failed; falling back to vanilla lightmap", var12);
      }
   }

   static void free() {
      if (lightmapUbo != null) {
         MappableRingBuffer old = lightmapUbo;
         RenderSystem.queueFencedTask(old::close);
         lightmapUbo = null;
      }

      if (adaptiveUbo != null) {
         MappableRingBuffer old = adaptiveUbo;
         RenderSystem.queueFencedTask(old::close);
         adaptiveUbo = null;
      }

      hasSnapshot = false;
      lastAppliedWeight = 0.0F;
      disabled = false;
   }

   static long passes() {
      return passes;
   }

   static boolean disabled() {
      return disabled;
   }
}
