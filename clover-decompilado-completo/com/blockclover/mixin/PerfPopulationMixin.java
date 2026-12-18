package com.blockclover.mixin;

import com.blockclover.combat.MimosaPlantTarget;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverPerson;
import com.blockclover.performance.PerfPopulation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerChunkCache.class})
abstract class PerfPopulationMixin implements PerfPopulation.LevelCounts {
   @Unique
   private int blockclover$npcs;
   @Unique
   private int blockclover$effects;

   @Inject(
      method = {"addEntity"},
      at = {@At("RETURN")}
   )
   private void blockclover$add(Entity entity, CallbackInfo ci) {
      this.blockclover$adjust(entity, 1);
   }

   @Inject(
      method = {"removeEntity"},
      at = {@At("RETURN")}
   )
   private void blockclover$remove(Entity entity, CallbackInfo ci) {
      this.blockclover$adjust(entity, -1);
   }

   @Unique
   private void blockclover$adjust(Entity entity, int delta) {
      if (entity instanceof CloverPerson || entity instanceof CloverBeast) {
         this.blockclover$npcs += delta;
      } else if (entity instanceof MimosaPlantTarget) {
         this.blockclover$effects += delta;
      }
   }

   @Override
   public int blockclover$trackedNpcs() {
      return this.blockclover$npcs;
   }

   @Override
   public int blockclover$trackedEffects() {
      return this.blockclover$effects;
   }
}
