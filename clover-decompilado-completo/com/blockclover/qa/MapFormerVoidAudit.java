package com.blockclover.qa;

import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.HageWorldgen;
import com.blockclover.worldgen.map.CloverMapUpdates;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate.Sampler;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class MapFormerVoidAudit {
   private static final int CX = 212;
   private static final int CZ = -27;
   private static final BlockPos GOLD = new BlockPos(3412, 80, -424);
   private int ticks;
   private boolean finished;

   static boolean registerIfRequested() {
      Path dir = Path.of("").toAbsolutePath().normalize();
      if (dir.getFileName().toString().startsWith("map-qa-void-") && Files.isRegularFile(dir.resolve("former-void-fixture"))) {
         MapFormerVoidAudit audit = new MapFormerVoidAudit();
         NeoForge.EVENT_BUS.addListener(Post.class, e -> audit.tick(e.getServer()));
         return true;
      } else {
         return false;
      }
   }

   // $VF: Could not verify finally blocks. A semaphore variable has been added to preserve control flow.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void tick(MinecraftServer server) {
      if (!this.finished) {
         Map<String, Object> result = new LinkedHashMap<>();
         ServerLevel level = server.getLevel(HageWorld.LEVEL);

         try {
            if (level == null) {
               throw new IllegalStateException("Hage dimension missing");
            }

            if (++this.ticks == 1) {
               for (int x = 212; x <= 213; x++) {
                  level.setChunkForced(x, -27, true);
                  level.getChunk(x, -27);
               }

               return;
            }

            CloverMapUpdates.Metrics metrics = CloverMapUpdates.metrics(level);
            if (this.ticks > 3600) {
               throw new IllegalStateException("Timed out waiting for the original released void: " + metrics);
            }

            if (!level.getBlockState(GOLD).is(Blocks.GOLD_BLOCK) || !level.getBlockState(new BlockPos(GOLD.getX(), 0, GOLD.getZ())).isAir()) {
               throw new IllegalStateException("Occupied former void changed");
            }

            BlockPos origin = new BlockPos(3392, 0, -432);
            if (metrics.changed() == 0L || !CloverMapUpdates.ready(level, origin)) {
               return;
            }

            LevelChunk chunk = level.getChunk(212, -27);
            int height = chunk.getHeight();
            BlockState[] expected = new BlockState[256 * height];
            Arrays.fill(expected, Blocks.AIR.defaultBlockState());
            HageWorldgen.baked().join().fill(212, -27, 0, height - 1, (xx, yx, zx, state) -> expected[(zx * 16 + xx) * height + yx] = state);
            MutableBlockPos at = new MutableBlockPos();
            LevelChunk occupied = level.getChunk(213, -27);
            int mismatch = 0;
            int occupiedMismatch = 0;
            int biomeMismatch = 0;

            for (int z = 0; z < 16; z++) {
               for (int x = 0; x < 16; x++) {
                  for (int y = 0; y < height; y++) {
                     at.set(origin.getX() + x, y, origin.getZ() + z);
                     if (chunk.getBlockState(at) != expected[(z * 16 + x) * height + y]) {
                        mismatch++;
                     }

                     at.set(origin.getX() + 16 + x, y, origin.getZ() + z);
                     Block owned = at.equals(GOLD) ? Blocks.GOLD_BLOCK : Blocks.AIR;
                     if (!occupied.getBlockState(at).is(owned)) {
                        occupiedMismatch++;
                     }
                  }
               }
            }

            BiomeSource source = level.getChunkSource().getGenerator().getBiomeSource();
            Sampler sampler = level.getChunkSource().randomState().sampler();

            for (int z = -108; z < -104; z++) {
               for (int x = 848; x < 852; x++) {
                  for (int y = 0; y < height / 4; y++) {
                     if (!chunk.getNoiseBiome(x, y, z).equals(source.getNoiseBiome(x, y, z, sampler))) {
                        biomeMismatch++;
                     }
                  }
               }
            }

            result.put("block_comparisons", expected.length);
            result.put("biome_comparisons", 16 * height / 4);
            result.put("block_mismatches", mismatch);
            result.put("occupied_block_comparisons", expected.length);
            result.put("occupied_block_mismatches", occupiedMismatch);
            result.put("biome_mismatches", biomeMismatch);
            result.put("gold_and_old_void_preserved", occupiedMismatch == 0);
            result.put("updated_cells", metrics.changed());
            if (mismatch != 0 || biomeMismatch != 0 || occupiedMismatch != 0) {
               throw new IllegalStateException("Fresh generated terrain or the protected occupied parcel disagrees with its reference");
            }

            result.put("status", "passed");
         } catch (Exception var27) {
            result.put("status", "failed");
            result.put("failure", var27.toString());
         }

         this.finished = true;
         boolean var24 = false /* VF: Semaphore variable */;

         try {
            var24 = true;
            Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(result));
            var24 = false;
         } catch (Exception var25) {
            throw new IllegalStateException(var25);
         } finally {
            if (var24) {
               if (level != null) {
                  for (int x = 212; x <= 213; x++) {
                     level.setChunkForced(x, -27, false);
                  }
               }

               server.halt(false);
            }
         }

         if (level != null) {
            for (int x = 212; x <= 213; x++) {
               level.setChunkForced(x, -27, false);
            }
         }

         server.halt(false);
      }
   }
}
