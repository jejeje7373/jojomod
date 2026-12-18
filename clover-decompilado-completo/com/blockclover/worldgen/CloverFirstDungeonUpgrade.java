package com.blockclover.worldgen;

import com.blockclover.registry.CloverAttachments;
import java.util.Arrays;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class CloverFirstDungeonUpgrade {
   private CloverFirstDungeonUpgrade() {
   }

   public static boolean isApplied(ChunkAccess chunk) {
      return Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.FIRST_DUNGEON_V1));
   }

   static void markGenerated(HageBaked baked, ChunkAccess chunk) {
      if (baked.firstDungeon.affectsChunk(chunk.getPos().x(), chunk.getPos().z())) {
         chunk.setData(CloverAttachments.FIRST_DUNGEON_V1, true);
      }
   }

   public static void prepareLighting(CompoundTag tag) {
      CompoundTag flags = tag.getCompoundOrEmpty("neoforge:attachments");
      if (flags.getCompoundOrEmpty("blockclover:continent_terrain_v1").getBooleanOr("done", false)
         && !flags.getCompoundOrEmpty("blockclover:first_dungeon_v1").getBooleanOr("done", false)
         && SerializableChunkData.getChunkStatusFromTag(tag).isOrAfter(ChunkStatus.NOISE)) {
         HageBaked baked = HageWorldgen.baked().getNow(null);
         if (baked != null && baked.firstDungeon.affectsChunk(tag.getIntOr("xPos", Integer.MIN_VALUE), tag.getIntOr("zPos", Integer.MIN_VALUE))) {
            tag.remove("isLightOn");

            for (Tag t : tag.getListOrEmpty("sections")) {
               if (t instanceof CompoundTag section) {
                  section.remove("BlockLight");
                  section.remove("SkyLight");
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
         HageBaked baked = HageWorldgen.baked().getNow(null);
         if (baked != null) {
            apply(baked, chunk);
         }
      }
   }

   public static int apply(HageBaked baked, ChunkAccess chunk) {
      int cx = chunk.getPos().x();
      int cz = chunk.getPos().z();
      if (baked.firstDungeon.affectsChunk(cx, cz)
         && !isApplied(chunk)
         && Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.CONTINENT_TERRAIN_V1))) {
         int min = Math.max(chunk.getMinY(), baked.firstDungeon.minY);
         int max = Math.min(chunk.getMaxY(), baked.firstDungeon.maxY);
         if (max < min) {
            return 0;
         } else {
            BlockState[] previous = new BlockState[(max - min + 1) * 256];
            baked.fillBeforeDungeon(cx, cz, chunk.getMinY(), max, (x, y, z, s) -> {
               if (y >= min) {
                  previous[y - min << 8 | z << 4 | x] = s;
               }
            });
            int[] changed = new int[]{0};
            baked.firstDungeon.place(cx, cz, min, max, (x, y, z, next) -> {
               BlockState old = previous[y - min << 8 | z << 4 | x];
               if (old == null) {
                  old = Blocks.AIR.defaultBlockState();
               }

               if (old != next && !old.hasBlockEntity()) {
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

                     changed[0]++;
                  }
               }
            });
            if (changed[0] != 0) {
               EnumSet<Types> maps = chunk.getPersistedStatus().heightmapsAfter();

               for (Types map : maps) {
                  Arrays.fill(chunk.getOrCreateHeightmapUnprimed(map).getRawData(), 0L);
               }

               Heightmap.primeHeightmaps(chunk, maps);
               chunk.setLightCorrect(false);
            }

            chunk.setData(CloverAttachments.FIRST_DUNGEON_V1, true);
            chunk.markUnsaved();
            return changed[0];
         }
      } else {
         return 0;
      }
   }
}
