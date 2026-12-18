package com.blockclover.worldgen;

import com.blockclover.BlockClover;
import com.blockclover.worldgen.map.CloverMapUpdates;
import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Util;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HageWorldgen {
   public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, "blockclover");
   private static volatile CompletableFuture<HageBaked> baked;
   private static boolean distantTerrain;

   private HageWorldgen() {
   }

   public static void register(IEventBus modBus) {
      GENERATORS.register(modBus);
      ContinentalBiomes.register(modBus);
      modBus.addListener(FMLCommonSetupEvent.class, event -> {
         HageLandmarks.CURRENT.validateDorm();
         CloverFirstDungeon.validateGate();
      });
      NeoForge.EVENT_BUS.addListener(CloverFirstDungeonGate::use);
      CloverMapUpdates.register(modBus);
      if (ModList.get().isLoaded("distanthorizons") && !"false".equals(System.getProperty("blockclover.distantLods"))) {
         try {
            HageDistantLods.register();
            distantTerrain = true;
         } catch (LinkageError var2) {
            BlockClover.LOGGER.warn("Distant Horizons integration unavailable for this API version", var2);
         }
      }

      NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class, e -> baked());
   }

   public static void refreshDistantTerrain(LevelChunk chunk) {
      if (distantTerrain) {
         try {
            HageDistantLods.refresh(chunk);
         } catch (LinkageError var2) {
            distantTerrain = false;
            BlockClover.LOGGER.warn("Disabled Distant Horizons terrain refresh for this API version", var2);
         }
      }
   }

   public static CompletableFuture<HageBaked> baked() {
      CompletableFuture<HageBaked> f = baked;
      if (f == null) {
         synchronized (HageWorldgen.class) {
            f = baked;
            if (f == null) {
               baked = f = CompletableFuture.supplyAsync(
                  () -> {
                     long t0 = System.nanoTime();
                     HageBaked b = HageBaked.bake(HageWorldData.load());
                     BlockClover.LOGGER
                        .info(
                           "Hage world data loaded in {} ms ({} placements, {} templates, {} unresolved states)",
                           new Object[]{(System.nanoTime() - t0) / 1000000L, b.data.placements.size(), b.data.templates.size(), b.misses.size()}
                        );
                     return b;
                  },
                  Util.backgroundExecutor().forName("hage_load")
               );
               f.whenComplete((b, error) -> {
                  if (error != null) {
                     BlockClover.LOGGER.error("Hage world data failed to load; Hage chunks will not generate", error);
                  }
               });
            }
         }
      }

      return f;
   }

   static {
      GENERATORS.register("hage", () -> HageChunkGenerator.CODEC);
   }
}
