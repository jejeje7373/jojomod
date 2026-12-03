package com.jojo.mod.mixin;

import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.jojo.mod.vampire.skill.impl.BloodsuckingSkill;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.SleepStatus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.raid.Raids;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.ticks.LevelTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerLevel.class})
public abstract class ServerLevelTimeStopMixin {
   private boolean jojo$isTimeStopped() {
      ServerLevel level = (ServerLevel)(Object)this;
      return TheWorldTimeStopManager.isActive(level) || TuskAct4VTimeStopManager.isActive(level);
   }

   private boolean jojo$isWorldSimulationPaused() {
      return this.jojo$isTimeStopped();
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/border/WorldBorder;tick()V"
      )
   )
   private void jojo$freezeWorldBorder(WorldBorder border) {
      if (!this.jojo$isWorldSimulationPaused()) {
         border.tick();
      }
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/players/SleepStatus;areEnoughSleeping(I)Z"
      )
   )
   private boolean jojo$freezeSleepAdvance(SleepStatus sleepStatus, int percentage) {
      return !this.jojo$isWorldSimulationPaused() && sleepStatus.areEnoughSleeping(percentage);
   }

   @Inject(
      method = {"advanceWeatherCycle"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeWeather(CallbackInfo ci) {
      if (this.jojo$isWorldSimulationPaused()) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"tickTime"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeWorldTime(CallbackInfo ci) {
      if (this.jojo$isWorldSimulationPaused()) {
         ci.cancel();
      }
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/ticks/LevelTicks;tick(JILjava/util/function/BiConsumer;)V"
      )
   )
   private <T> void jojo$freezeScheduledTicks(LevelTicks<T> ticks, long gameTime, int maximumTicks, BiConsumer<BlockPos, T> ticker) {
      if (!this.jojo$isWorldSimulationPaused()) {
         ticks.tick(gameTime, maximumTicks, ticker);
      }
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/raid/Raids;tick()V"
      )
   )
   private void jojo$freezeRaids(Raids raids) {
      if (!this.jojo$isWorldSimulationPaused()) {
         raids.tick();
      }
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerChunkCache;tick(Ljava/util/function/BooleanSupplier;Z)V"
      )
   )
   private void jojo$freezeChunkSimulation(ServerChunkCache chunkSource, BooleanSupplier hasTimeLeft, boolean tickChunks) {
      boolean timeStopped = this.jojo$isWorldSimulationPaused();
      chunkSource.tick(hasTimeLeft, tickChunks && !timeStopped);
      if (timeStopped) {
         ChunkMapTimeStopInvoker chunkMap = (ChunkMapTimeStopInvoker)chunkSource.chunkMap;
         chunkMap.jojo$tickEntityTracking();

         for (ChunkHolder holder : chunkMap.jojo$getVisibleChunkHolders()) {
            LevelChunk chunk = holder.getTickingChunk();
            if (chunk == null) {
               chunk = holder.getFullChunk();
            }

            if (chunk != null) {
               holder.broadcastChanges(chunk);
            }
         }
      }
   }

   @Inject(
      method = {"runBlockEvents"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeBlockEvents(CallbackInfo ci) {
      if (this.jojo$isWorldSimulationPaused()) {
         ci.cancel();
      }
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/dimension/end/EndDragonFight;tick()V"
      )
   )
   private void jojo$freezeDragonFight(EndDragonFight dragonFight) {
      if (!this.jojo$isWorldSimulationPaused()) {
         dragonFight.tick();
      }
   }

   @Inject(
      method = {"tickNonPassenger"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeNonOwnerEntity(Entity entity, CallbackInfo ci) {
      if (TheWorldTimeStopManager.shouldFreeze(entity) || TuskAct4VTimeStopManager.shouldFreeze(entity)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"tickNonPassenger"},
      at = {@At("RETURN")}
   )
   private void jojo$reassertScriptedNonPassengerTransform(Entity entity, CallbackInfo ci) {
      BloodsuckingSkill.reassertCapturedTargetAfterEntityTick(entity);
      TuskCombatHandler.reassertAct4VVictimAfterEntityTick(entity);
   }

   @Inject(
      method = {"tickPassenger"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeNonOwnerPassenger(Entity vehicle, Entity passenger, CallbackInfo ci) {
      if (TheWorldTimeStopManager.shouldFreeze(passenger) || TuskAct4VTimeStopManager.shouldFreeze(passenger)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"tickPassenger"},
      at = {@At("RETURN")}
   )
   private void jojo$reassertScriptedPassengerTransform(Entity vehicle, Entity passenger, CallbackInfo ci) {
      BloodsuckingSkill.reassertCapturedTargetAfterEntityTick(passenger);
      TuskCombatHandler.reassertAct4VVictimAfterEntityTick(passenger);
   }
}
