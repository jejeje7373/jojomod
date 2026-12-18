package com.blockclover.worldgen;

import com.blockclover.registry.CloverAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;

public final class HeadquartersUpgrade {
   private HeadquartersUpgrade() {
   }

   static void markGenerated(HageBaked baked, ChunkAccess chunk) {
      if (baked.headquarters.chunk(chunk.getPos().x(), chunk.getPos().z()) != null) {
         chunk.setData(CloverAttachments.SQUAD_HEADQUARTERS_V1, true);
      }
   }

   public static void prepareLighting(CompoundTag tag) {
      CompoundTag flags = tag.getCompoundOrEmpty("neoforge:attachments");
      if (flags.getCompoundOrEmpty("blockclover:continent_terrain_v1").getBooleanOr("done", false)
         && !flags.getCompoundOrEmpty("blockclover:squad_headquarters_v1").getBooleanOr("done", false)
         && SerializableChunkData.getChunkStatusFromTag(tag).isOrAfter(ChunkStatus.NOISE)) {
         HageBaked baked = HageWorldgen.baked().getNow(null);
         if (baked != null && baked.headquarters.chunk(tag.getIntOr("xPos", Integer.MIN_VALUE), tag.getIntOr("zPos", Integer.MIN_VALUE)) != null) {
            tag.remove("isLightOn");

            for (Tag t : tag.getListOrEmpty("sections")) {
               if (t instanceof CompoundTag section) {
                  section.remove("SkyLight");
                  section.remove("BlockLight");
               }
            }
         }
      }
   }

   public static void repairDecoded(ServerLevel level, ProtoChunk decoded) {
      if (isHage(level) && decoded.getPersistedStatus().isOrAfter(ChunkStatus.NOISE)) {
         applyCells((ChunkAccess)(decoded instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : decoded));
      }
   }

   public static int apply(LevelChunk chunk) {
      return chunk.getLevel() instanceof ServerLevel level && isHage(level) ? applyCells(chunk) : 0;
   }

   private static boolean isHage(ServerLevel level) {
      return level.dimension() == HageWorld.LEVEL && level.getChunkSource().getGenerator() instanceof HageChunkGenerator;
   }

   private static int applyCells(ChunkAccess chunk) {
      if (Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.CONTINENT_TERRAIN_V1))
         && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.SQUAD_HEADQUARTERS_V1))) {
         int cx = chunk.getPos().x();
         int cz = chunk.getPos().z();
         HageBaked baked = HageWorldgen.baked().getNow(null);
         if (baked != null && baked.headquarters.chunk(cx, cz) != null) {
            int min = chunk.getMinY();
            int max = chunk.getMaxY();
            BlockState[] before = new BlockState[chunk.getHeight() * 256];
            BlockState[] after = new BlockState[before.length];
            baked.fillBeforeHeadquarters(cx, cz, min, max, (xx, yx, zx, s) -> before[(yx - min) * 256 + zx * 16 + xx] = s);
            baked.fillBeforeCapital(cx, cz, min, max, (xx, yx, zx, s) -> after[(yx - min) * 256 + zx * 16 + xx] = s);
            BlockState air = Blocks.AIR.defaultBlockState();
            int changed = 0;

            for (int i = 0; i < before.length; i++) {
               if (before[i] != after[i]) {
                  BlockState old = before[i] == null ? air : before[i];
                  BlockState next = after[i] == null ? air : after[i];
                  if (old != next && !old.hasBlockEntity()) {
                     int y = min + (i >>> 8);
                     int x = i & 15;
                     int z = i >>> 4 & 15;
                     LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                     if (section.getBlockState(x, y & 15, z) == old) {
                        section.setBlockState(x, y & 15, z, next, false);
                        if (next.hasBlockEntity()) {
                           BlockPos pos = new BlockPos((cx << 4) + x, y, (cz << 4) + z);
                           BlockEntity entity = HageBaked.blockEntity(pos, next);
                           if (entity != null) {
                              chunk.setBlockEntity(entity);
                           }
                        }

                        changed++;
                     }
                  }
               }
            }

            if (changed != 0) {
               Heightmap.primeHeightmaps(chunk, chunk.getPersistedStatus().heightmapsAfter());
               chunk.setLightCorrect(false);
            }

            chunk.setData(CloverAttachments.SQUAD_HEADQUARTERS_V1, true);
            chunk.setData(CloverAttachments.SQUAD_BUILDS_V1, true);
            chunk.markUnsaved();
            return changed;
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }
}
