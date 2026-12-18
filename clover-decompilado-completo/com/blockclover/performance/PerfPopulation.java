package com.blockclover.performance;

import com.blockclover.magic.CloverCastService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

public final class PerfPopulation {
   private PerfPopulation() {
   }

   public static PerfPopulation.Population read(MinecraftServer server) {
      int npcs = 0;
      int effects = 0;

      for (ServerLevel level : server.getAllLevels()) {
         PerfPopulation.LevelCounts counts = (PerfPopulation.LevelCounts)level.getChunkSource();
         npcs += counts.blockclover$trackedNpcs();
         effects += counts.blockclover$trackedEffects();
      }

      return new PerfPopulation.Population(server.getPlayerCount(), npcs, effects, CloverCastService.activeCastCount());
   }

   public interface LevelCounts {
      int blockclover$trackedNpcs();

      int blockclover$trackedEffects();
   }

   public record Population(int players, int npcs, int effectEntities, int activeCasts) {
   }
}
