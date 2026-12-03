package com.jojo.mod.mixin.client;

import com.jojo.mod.client.stand.ClientTimeStopState;
import java.util.function.BooleanSupplier;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.border.WorldBorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientLevel.class})
public abstract class ClientLevelTimeStopMixin {
   private boolean jojo$isWorldSimulationPaused() {
      return ClientTimeStopState.isActive();
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/border/WorldBorder;tick()V"
      )
   )
   private void jojo$freezeClientBorder(WorldBorder border) {
      if (!this.jojo$isWorldSimulationPaused()) {
         border.tick();
      }
   }

   @Inject(
      method = {"tickTime"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeClientTime(CallbackInfo ci) {
      if (this.jojo$isWorldSimulationPaused()) {
         ci.cancel();
      }
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;tick(Ljava/util/function/BooleanSupplier;Z)V"
      )
   )
   private void jojo$freezeClientChunkSimulation(ClientChunkCache chunkSource, BooleanSupplier hasTimeLeft, boolean tickChunks) {
      chunkSource.tick(hasTimeLeft, tickChunks && !this.jojo$isWorldSimulationPaused());
   }

   @Inject(
      method = {"tickNonPassenger"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeClientEntity(Entity entity, CallbackInfo ci) {
      if (ClientTimeStopState.shouldFreezeEntity(entity)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"tickPassenger"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeClientPassenger(Entity vehicle, Entity passenger, CallbackInfo ci) {
      if (ClientTimeStopState.shouldFreezeEntity(passenger)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"animateTick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeAmbientParticles(int x, int y, int z, CallbackInfo ci) {
      if (this.jojo$isWorldSimulationPaused()) {
         ci.cancel();
      }
   }
}
