package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageLayoutUpgrade;
import com.blockclover.worldgen.HageSkullUpgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

final class HageForecourtUpgradeQa {
   private HageForecourtUpgradeQa() {
   }

   static boolean check(ServerLevel level) {
      for (int version = 0; version <= 3; version++) {
         if (!check(level, version)) {
            return false;
         }
      }

      return true;
   }

   private static boolean check(ServerLevel level, int version) {
      BlockPos worn = new BlockPos(-326, 65, -2);
      BlockPos rooted = worn.east();
      BlockPos builtOn = rooted.east();
      BlockPos replaced = builtOn.east();
      BlockPos mined = replaced.east();
      BlockPos shortGrass = new BlockPos(-336, 66, -15);
      LevelChunk sample = new LevelChunk(level, ChunkPos.containing(worn));
      if (version >= 1) {
         sample.setData(CloverAttachments.HAGE_DEMON_SKULL_V1, true);
      }

      if (version >= 2) {
         sample.setData(CloverAttachments.HAGE_DEMON_SKULL_V2, true);
      }

      if (version >= 3) {
         sample.setData(CloverAttachments.HAGE_DEMON_SKULL_V3, true);
      }

      boolean first = version == 0;
      set(sample, worn, first ? Blocks.DIORITE : custom("hage_worn_earth"));
      set(sample, worn.above(), first ? Blocks.DIORITE : Blocks.AIR);
      set(sample, rooted, first ? Blocks.CALCITE : Blocks.ROOTED_DIRT);
      set(sample, rooted.above(), first ? Blocks.CALCITE : Blocks.AIR);
      set(sample, builtOn, first ? Blocks.DIORITE : Blocks.ROOTED_DIRT);
      set(sample, builtOn.above(), Blocks.GOLD_BLOCK);
      Block floorEdit = first ? custom("hage_verge_grass") : Blocks.DIAMOND_BLOCK;
      set(sample, replaced, floorEdit);
      set(sample, replaced.above(), first ? Blocks.DIORITE : Blocks.AIR);
      set(sample, mined, Blocks.AIR);
      set(sample, mined.above(), first ? custom("hage_cliff_stone") : Blocks.AIR);
      set(sample, shortGrass.below(), first ? custom("hage_cliff_stone") : custom("hage_grass_block"));
      set(sample, shortGrass, first ? custom("hage_dirt") : (version < 3 ? Blocks.AIR : custom("hage_meadow_grass_low")));
      sample.setLightCorrect(true);
      if (HageSkullUpgrade.apply(sample) > 0
         && !sample.isLightCorrect()
         && Boolean.TRUE.equals(sample.getExistingDataOrNull(HageLayoutUpgrade.FORECOURT))
         && sample.getBlockState(worn).is(custom("hage_verge_mixed"))
         && sample.getBlockState(rooted).is(custom("hage_verge_grass"))
         && sample.getBlockState(worn.above()).is(custom("hage_meadow_grass_low"))
         && sample.getBlockState(rooted.above()).is(custom("hage_meadow_grass_low"))
         && sample.getBlockState(builtOn.above()).is(Blocks.GOLD_BLOCK)
         && sample.getBlockState(replaced).is(floorEdit)
         && sample.getBlockState(replaced.above()).isAir()
         && sample.getBlockState(mined).isAir()
         && sample.getBlockState(mined.above()).isAir()
         && sample.getBlockState(shortGrass).is(custom("hage_meadow_grass"))) {
         set(sample, worn.above(), Blocks.AIR);
         return HageSkullUpgrade.apply(sample) == 0 && sample.getBlockState(worn.above()).isAir();
      } else {
         return false;
      }
   }

   private static Block custom(String path) {
      return (Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id(path)).orElseThrow();
   }

   private static void set(LevelChunk chunk, BlockPos pos, Block block) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, block.defaultBlockState(), false);
   }
}
