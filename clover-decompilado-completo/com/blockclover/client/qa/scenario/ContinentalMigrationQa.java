package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.ContinentalUpgrade;
import com.blockclover.worldgen.HageEasternUpgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

final class ContinentalMigrationQa {
   private ContinentalMigrationQa() {
   }

   static void checkBiomes(ChunkAccess chunk, ClientAudit.Script script, String side) {
      if (chunk != null && chunk.getMinY() == 0 && chunk.getHeight() == 656) {
         int lower = 0;
         int upper = 0;
         int edited = 0;
         String firstMismatch = "";

         for (int x = -304; x < -288; x += 4) {
            for (int z = -128; z < -112; z += 4) {
               for (int y = 0; y < chunk.getHeight(); y += 4) {
                  String expected = "blockclover:neutral";
                  if (x == -300 && y == 84 && z == -124) {
                     expected = "minecraft:desert";
                  }

                  if (x == -296 && y == 88 && z == -120) {
                     expected = "minecraft:plains";
                  }

                  String actual = ((ResourceKey)chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2).unwrapKey().orElseThrow()).identifier().toString();
                  if (!expected.equals(actual)) {
                     if (firstMismatch.isEmpty()) {
                        firstMismatch = " First mismatch at " + x + "," + y + "," + z + ": " + actual;
                     }
                  } else if (!expected.equals("blockclover:neutral")) {
                     edited++;
                  } else if (y >= 256) {
                     upper++;
                  } else {
                     lower++;
                  }
               }
            }
         }

         int expectedUpper = (chunk.getHeight() - 256) * 4;
         HageQa.result(
            script,
            "saved_neutral_biomes_" + side,
            lower == 1022 && upper == expectedUpper && edited == 2,
            lower
               + "/1022 old Hage quarts converted, "
               + upper
               + "/"
               + expectedUpper
               + " extended sky quarts Neutral, "
               + edited
               + "/2 saved biome edits retained."
               + firstMismatch
         );
      } else {
         script.fail(side + " did not load the released (−19,−8) chunk at its extended 656-block height");
      }
   }

   static void check(ServerLevel level, ClientAudit.Script script) {
      ServerChunkCache source = level.getChunkSource();
      LevelChunk rim = source.getChunkNow(211, -27);
      LevelChunk requeued = source.getChunkNow(212, -27);
      LevelChunk editedVoid = source.getChunkNow(213, -27);
      if (rim != null && requeued != null && editedVoid != null) {
         BlockPos emerald = new BlockPos(3385, 201, -424);
         BlockPos cleared = new BlockPos(3384, 201, -424);
         HageQa.result(
            script,
            "released_rim_preserves_builder_edit",
            rim.getBlockState(emerald).is(Blocks.EMERALD_BLOCK) && rim.getBlockState(cleared).isAir(),
            "Emerald at Y201; adjacent formerly solid Y201=" + rim.getBlockState(cleared)
         );
         BlockPos gold = new BlockPos(3412, 80, -424);
         HageQa.result(
            script,
            "occupied_old_void_untouched",
            editedVoid.getBlockState(gold).is(Blocks.GOLD_BLOCK)
               && editedVoid.getBlockState(gold.above()).isAir()
               && editedVoid.getBlockState(gold.atY(0)).isAir()
               && !Boolean.TRUE.equals(editedVoid.getExistingDataOrNull(CloverAttachments.CONTINENT_TERRAIN_V1)),
            "Custom gold cell, air below and above; current biome " + ((ResourceKey)level.getBiome(gold).unwrapKey().orElseThrow()).identifier()
         );
         HageQa.result(
            script,
            "pristine_old_void_regenerated",
            requeued.getBlockState(new BlockPos(3392, 0, -424)).is(Blocks.BEDROCK)
               && requeued.getBlockState(new BlockPos(3392, 161, -424)).is(Blocks.GRASS_BLOCK)
               && Boolean.TRUE.equals(requeued.getExistingDataOrNull(CloverAttachments.CONTINENT_TERRAIN_V1)),
            "Previously empty released FULL chunk now contains the registered Y161 meadow and its migration marker"
         );
         CompoundTag saved = SerializableChunkData.copyOf(level, rim).write();
         boolean serialized = saved.getCompoundOrEmpty("neoforge:attachments")
            .getCompoundOrEmpty("blockclover:continent_terrain_v1")
            .getBooleanOr("done", false);
         CompoundTag before = saved.copy();
         boolean reclassified = HageEasternUpgrade.prepareContinentalVoid(saved);
         ContinentalUpgrade.prepareLighting(level, saved);
         ContinentalUpgrade.repairDecoded(level, new ImposterProtoChunk(rim, false));
         HageQa.result(
            script,
            "saved_continental_upgrade_is_idempotent",
            serialized && !reclassified && saved.equals(before) && rim.getBlockState(emerald).is(Blocks.EMERALD_BLOCK) && rim.getBlockState(cleared).isAir(),
            "Persisted revision=" + serialized + ", second read requeued=" + reclassified + ", NBT unchanged=" + saved.equals(before)
         );
      } else {
         script.fail("Three released FULL chunks were not loaded together at the continental join");
      }
   }
}
