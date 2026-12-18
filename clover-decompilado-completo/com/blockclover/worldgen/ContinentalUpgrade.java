package com.blockclover.worldgen;

import com.blockclover.registry.CloverAttachments;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ContinentalUpgrade {
   private ContinentalUpgrade() {
   }

   static boolean mayMigrateLegacyTag(CompoundTag tag) {
      int cx = tag.getIntOr("xPos", Integer.MIN_VALUE);
      int cz = tag.getIntOr("zPos", Integer.MIN_VALUE);
      if (cx >= -72 && cx < 212 && cz >= -48 && cz < 48 && SerializableChunkData.getChunkStatusFromTag(tag).isOrAfter(ChunkStatus.NOISE)) {
         CompoundTag flags = tag.getCompoundOrEmpty("neoforge:attachments");
         return !flags.getCompoundOrEmpty("blockclover:continent_terrain_v1").getBooleanOr("done", false)
               && (cx < 48 || flags.getCompoundOrEmpty("blockclover:hage_east_baked").getBooleanOr("baked", false))
            ? cx >= -48 || hasGeneratedFloor(tag)
            : false;
      } else {
         return false;
      }
   }

   public static void prepareLighting(ServerLevel level, CompoundTag tag) {
      if (mayMigrateLegacyTag(tag)) {
         int cx = tag.getIntOr("xPos", Integer.MIN_VALUE);
         int cz = tag.getIntOr("zPos", Integer.MIN_VALUE);
         if (level.getChunkSource().getGenerator().getBiomeSource() instanceof ContinentalBiomes) {
            ContinentalBiomes.prepareLegacyUpperBiomes(tag);
         }

         HageBaked baked = HageWorldgen.baked().getNow(null);
         if (baked != null && baked.changesOldChunk(cx, cz)) {
            tag.remove("isLightOn");

            for (Tag item : tag.getListOrEmpty("sections")) {
               if (item instanceof CompoundTag section) {
                  section.remove("SkyLight");
                  section.remove("BlockLight");
               }
            }
         }
      }
   }

   public static void repairDecoded(ServerLevel level, ProtoChunk decoded) {
      if (level.dimension() == HageWorld.LEVEL
         && level.getChunkSource().getGenerator() instanceof HageChunkGenerator
         && decoded.getPersistedStatus().isOrAfter(ChunkStatus.NOISE)) {
         ChunkAccess chunk = (ChunkAccess)(decoded instanceof ImposterProtoChunk wrapper ? wrapper.getWrapped() : decoded);
         int cx = chunk.getPos().x();
         int cz = chunk.getPos().z();
         if (HageWorld.inRegion(cx << 4, cz << 4)
            && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.CONTINENT_TERRAIN_V1))
            && (cx < 48 || Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.HAGE_EAST_BAKED)))) {
            if (cx >= -48 || hasGeneratedFloor(chunk)) {
               HageBaked baked = HageWorldgen.baked().getNow(null);
               if (baked != null) {
                  if (baked.changesOldChunk(cx, cz)) {
                     applyDelta(baked, chunk, cx, cz);
                  }

                  ContinentalBiomes.repairSavedChunk(level, chunk);
                  chunk.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
                  chunk.markUnsaved();
               }
            }
         }
      }
   }

   private static boolean hasGeneratedFloor(CompoundTag tag) {
      for (Tag entry : tag.getListOrEmpty("sections")) {
         if (entry instanceof CompoundTag section && section.getByteOr("Y", (byte)-128) == 0) {
            for (Tag block : section.getCompoundOrEmpty("block_states").getListOrEmpty("palette")) {
               if (block instanceof CompoundTag state && "minecraft:bedrock".equals(state.getStringOr("Name", ""))) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static boolean hasGeneratedFloor(ChunkAccess chunk) {
      LevelChunkSection bottom = chunk.getSection(chunk.getSectionIndex(0));
      int bedrock = 0;

      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            if (bottom.getBlockState(x, 0, z).is(Blocks.BEDROCK)) {
               if (++bedrock > 128) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static void applyDelta(HageBaked baked, ChunkAccess chunk, int cx, int cz) {
      int min = chunk.getMinY();
      int max = chunk.getMaxY();
      BlockState air = Blocks.AIR.defaultBlockState();
      BlockState[] old = new BlockState[chunk.getHeight() * 256];
      BlockState[] next = new BlockState[old.length];
      baked.fillLegacy(cx, cz, min, Math.min(255, max), (xx, yx, zx, s) -> old[(yx - min) * 256 + zx * 16 + xx] = s);
      baked.fillBeforeHeadquarters(cx, cz, min, max, (xx, yx, zx, s) -> next[(yx - min) * 256 + zx * 16 + xx] = s);
      boolean changed = false;

      for (int i = 0; i < old.length; i++) {
         if (old[i] != next[i]) {
            BlockState before = old[i] == null ? air : old[i];
            BlockState after = next[i] == null ? air : next[i];
            if (before != after && !before.hasBlockEntity() && !after.hasBlockEntity()) {
               int y = min + (i >>> 8);
               int x = i & 15;
               int z = i >>> 4 & 15;
               LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
               if (section.getBlockState(x, y & 15, z) == before) {
                  section.setBlockState(x, y & 15, z, after, false);
                  changed = true;
               }
            }
         }
      }

      if (changed) {
         Heightmap.primeHeightmaps(chunk, chunk.getPersistedStatus().heightmapsAfter());
         chunk.setLightCorrect(false);
      }
   }
}
