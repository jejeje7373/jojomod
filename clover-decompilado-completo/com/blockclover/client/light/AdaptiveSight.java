package com.blockclover.client.light;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.config.CloverClientConfig;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.LightLayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class AdaptiveSight {
   private static double currentAdapt = 0.0;
   private static double lastTargetDark = 0.0;
   private static float effectiveWeight = 0.0F;
   private static float postWeight = 0.0F;
   private static long lastFrameNanos = 0L;
   private static boolean sensorErrorLogged;
   @Nullable
   private static Integer qaPercentOverride;
   private static boolean qaInstantAdapt;

   private AdaptiveSight() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(AdaptiveSightLightmap::registerPipelines);
      modBus.addListener(AdaptiveSightPost::registerPipelines);
      modBus.addListener(event -> event.addListener(BlockClover.id("adaptive_sight"), (ResourceManagerReloadListener)manager -> free()));
      NeoForge.EVENT_BUS.addListener(AdaptiveSightPost::onAfterLevel);
      NeoForge.EVENT_BUS.addListener(event -> {
         resetState();
         free();
      });
   }

   public static void onLightmapRendered(LightmapRenderState state, GpuTextureView targetView) {
      updateSensor(state);
      boolean packActive = CharacterOutline.shaderPackInUse();
      float plainWeight = packActive ? 0.0F : effectiveWeight;
      AdaptiveSightLightmap.onLightmapRendered(state, targetView, plainWeight);
   }

   private static void updateSensor(LightmapRenderState state) {
      try {
         readSensor(state);
      } catch (RuntimeException var2) {
         currentAdapt = 0.0;
         lastTargetDark = 0.0;
         effectiveWeight = 0.0F;
         postWeight = 0.0F;
         if (!sensorErrorLogged) {
            sensorErrorLogged = true;
            BlockClover.LOGGER.warn("Adaptive Sight: light sensor failed; lift off this frame", var2);
         }
      }
   }

   private static void readSensor(LightmapRenderState state) {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      LocalPlayer player = mc.player;
      if (level != null && player != null) {
         BlockPos eyePos = BlockPos.containing(player.getEyePosition());
         int skyLight = level.getBrightness(LightLayer.SKY, eyePos);
         int blockLight = level.getBrightness(LightLayer.BLOCK, eyePos);
         if (skyLight == 0 && blockLight == 0) {
            BlockPos feetPos = player.blockPosition();
            skyLight = Math.max(skyLight, level.getBrightness(LightLayer.SKY, feetPos));
            blockLight = Math.max(blockLight, level.getBrightness(LightLayer.BLOCK, feetPos));
         }

         AdaptiveSightRules.SensorInput input = new AdaptiveSightRules.SensorInput(
            state.skyFactor, skyLight, blockLight, state.bossOverlayWorldDarkening, state.nightVisionEffectIntensity, state.darknessEffectScale
         );
         double target = AdaptiveSightRules.computeDarknessTarget(input);
         lastTargetDark = target;
         long now = System.nanoTime();
         double dt = lastFrameNanos == 0L ? 0.0 : Math.min(0.25, Math.max(0.0, (now - lastFrameNanos) / 1.0E9));
         lastFrameNanos = now;
         if (qaInstantAdapt) {
            currentAdapt = target;
         } else if (dt > 0.0) {
            currentAdapt = AdaptiveSightRules.stepAdaptation(currentAdapt, target, dt);
         }

         int percent = qaPercentOverride != null ? qaPercentOverride : CloverClientConfig.adaptiveSight();
         double strength = AdaptiveSightRules.strengthFromPercent(percent);
         double w = strength * currentAdapt;
         effectiveWeight = w <= 5.0E-4 ? 0.0F : (float)w;
         postWeight = effectiveWeight == 0.0F ? 0.0F : (float)(AdaptiveSightRules.postStrengthFromPercent(percent) * currentAdapt);
      } else {
         currentAdapt = 0.0;
         lastTargetDark = 0.0;
         effectiveWeight = 0.0F;
         postWeight = 0.0F;
         lastFrameNanos = 0L;
      }
   }

   static float effectiveWeight() {
      return effectiveWeight;
   }

   static float postWeight() {
      return postWeight;
   }

   private static void resetState() {
      currentAdapt = 0.0;
      lastTargetDark = 0.0;
      effectiveWeight = 0.0F;
      postWeight = 0.0F;
      lastFrameNanos = 0L;
      qaPercentOverride = null;
      qaInstantAdapt = false;
   }

   private static void free() {
      AdaptiveSightLightmap.free();
      AdaptiveSightPost.free();
   }

   public static AdaptiveSight.Stats stats() {
      int pct = qaPercentOverride != null ? qaPercentOverride : CloverClientConfig.adaptiveSight();
      AdaptiveSightPost.GpuTiming t = AdaptiveSightPost.gpuTiming();
      return new AdaptiveSight.Stats(
         pct,
         lastTargetDark,
         currentAdapt,
         effectiveWeight,
         CharacterOutline.shaderPackInUse(),
         AdaptiveSightPost.lastFrameUsedDhDepth(),
         AdaptiveSightLightmap.passes(),
         AdaptiveSightPost.passes(),
         AdaptiveSightLightmap.disabled(),
         AdaptiveSightPost.disabled(),
         t.samples(),
         t.meanMs(),
         t.maxMs(),
         t.available()
      );
   }

   public static void setQaOverride(@Nullable Integer percent, boolean instantAdapt) {
      qaPercentOverride = percent;
      qaInstantAdapt = instantAdapt;
   }

   public static void setGpuTimingEnabled(boolean enabled) {
      AdaptiveSightPost.setGpuTimingEnabled(enabled);
   }

   public record Stats(
      int activePercent,
      double targetDark,
      double currentAdapt,
      float effectiveWeight,
      boolean shaderPackInUse,
      boolean dhDepthUsed,
      long lightmapPasses,
      long postPasses,
      boolean lightmapDisabled,
      boolean postDisabled,
      long gpuSamples,
      double gpuMeanMs,
      double gpuMaxMs,
      boolean gpuTimingAvailable
   ) {
   }
}
