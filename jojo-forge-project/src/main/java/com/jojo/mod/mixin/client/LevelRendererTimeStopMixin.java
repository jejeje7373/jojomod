package com.jojo.mod.mixin.client;

import com.jojo.mod.client.stand.ClientTimeStopState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LevelRenderer.class})
public abstract class LevelRendererTimeStopMixin {
   @Shadow
   private int ticks;
   @Unique
   private boolean jojo$weatherClockFrozen;
   @Unique
   private int jojo$frozenWeatherTicks;
   @Unique
   private int jojo$liveRendererTicks;
   @Unique
   private boolean jojo$restoreRendererTicks;

   @Inject(
      method = {"tickRain"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeRainAndSnow(Camera camera, CallbackInfo ci) {
      if (ClientTimeStopState.isActive()) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V"},
      at = {@At("HEAD")},
      require = 1
   )
   private void jojo$freezePrecipitationClock(LightTexture lightTexture, float partialTick, double cameraX, double cameraY, double cameraZ, CallbackInfo ci) {
      this.jojo$beginFrozenWeatherClock();
   }

   @Inject(
      method = {"renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V"},
      at = {@At("RETURN")},
      require = 1
   )
   private void jojo$restoreAfterPrecipitation(LightTexture lightTexture, float partialTick, double cameraX, double cameraY, double cameraZ, CallbackInfo ci) {
      this.jojo$endFrozenWeatherClock();
   }

   @ModifyVariable(
      method = {"renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0,
      require = 1
   )
   private float jojo$freezePrecipitationPartialTick(float partialTick) {
      return ClientTimeStopState.getFrozenWorldRenderPartialTick(partialTick);
   }

   @Inject(
      method = {"renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FDDD)V"},
      at = {@At("HEAD")},
      require = 1
   )
   private void jojo$freezeCloudClock(
      PoseStack poseStack, Matrix4f projectionMatrix, float partialTick, double cameraX, double cameraY, double cameraZ, CallbackInfo ci
   ) {
      this.jojo$beginFrozenWeatherClock();
   }

   @Inject(
      method = {"renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FDDD)V"},
      at = {@At("RETURN")},
      require = 1
   )
   private void jojo$restoreAfterClouds(
      PoseStack poseStack, Matrix4f projectionMatrix, float partialTick, double cameraX, double cameraY, double cameraZ, CallbackInfo ci
   ) {
      this.jojo$endFrozenWeatherClock();
   }

   @ModifyVariable(
      method = {"renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FDDD)V"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0,
      require = 1
   )
   private float jojo$freezeCloudPartialTick(float partialTick) {
      return ClientTimeStopState.getFrozenWorldRenderPartialTick(partialTick);
   }

   @Unique
   private void jojo$beginFrozenWeatherClock() {
      if (!ClientTimeStopState.isActive()) {
         this.jojo$weatherClockFrozen = false;
      } else {
         if (!this.jojo$weatherClockFrozen) {
            this.jojo$weatherClockFrozen = true;
            this.jojo$frozenWeatherTicks = this.ticks;
         }

         this.jojo$liveRendererTicks = this.ticks;
         this.ticks = this.jojo$frozenWeatherTicks;
         this.jojo$restoreRendererTicks = true;
      }
   }

   @Unique
   private void jojo$endFrozenWeatherClock() {
      if (this.jojo$restoreRendererTicks) {
         this.ticks = this.jojo$liveRendererTicks;
         this.jojo$restoreRendererTicks = false;
      }
   }
}
