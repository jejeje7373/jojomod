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
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class ContinentalOverhaulUpgrade {
   private ContinentalOverhaulUpgrade() {
   }

   public static boolean isApplied(ChunkAccess chunk) {
      return Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.CONTINENT_OVERHAUL_V1));
   }

   static void markGenerated(HageBaked baked, ChunkAccess chunk) {
      if (baked.wonders.affectsChunk(chunk.getPos().x(), chunk.getPos().z())) {
         chunk.setData(CloverAttachments.CONTINENT_OVERHAUL_V1, true);
      }
   }

   static boolean isProtectedOrBuilt(HageBaked baked, int cx, int cz) {
      if (!baked.affectsCapitalChunk(cx, cz)
         && !baked.saussy.affectsChunk(cx, cz)
         && !baked.firstDungeon.affectsChunk(cx, cz)
         && baked.headquarters.chunk(cx, cz) == null) {
         int bx = cx << 4;
         int bz = cz << 4;
         ContinentalTerrain.Page page = baked.continent.page(bx, bz);
         return page.protectedGround(bx, bz)
            || page.protectedGround(bx + 15, bz)
            || page.protectedGround(bx, bz + 15)
            || page.protectedGround(bx + 15, bz + 15);
      } else {
         return true;
      }
   }

   public static void prepareLighting(CompoundTag tag) {
      CompoundTag flags = tag.getCompoundOrEmpty("neoforge:attachments");
      if (flags.getCompoundOrEmpty("blockclover:continent_terrain_v1").getBooleanOr("done", false)
         && !flags.getCompoundOrEmpty("blockclover:continent_overhaul_v1").getBooleanOr("done", false)
         && SerializableChunkData.getChunkStatusFromTag(tag).isOrAfter(ChunkStatus.NOISE)) {
         HageBaked baked = HageWorldgen.baked().getNow(null);
         int cx = tag.getIntOr("xPos", Integer.MIN_VALUE);
         int cz = tag.getIntOr("zPos", Integer.MIN_VALUE);
         if (baked != null && baked.wonders.affectsChunk(cx, cz) && !isProtectedOrBuilt(baked, cx, cz)) {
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

   public static int apply(HageBaked baked, ChunkAccess chunk) {
      return applyCells(baked, chunk);
   }

   private static boolean isHage(ServerLevel level) {
      return level.dimension() == HageWorld.LEVEL && level.getChunkSource().getGenerator() instanceof HageChunkGenerator;
   }

   private static int applyCells(ChunkAccess chunk) {
      HageBaked baked = HageWorldgen.baked().getNow(null);
      return baked == null ? 0 : applyCells(baked, chunk);
   }

   private static int applyCells(HageBaked baked, ChunkAccess chunk) {
      if (Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.CONTINENT_TERRAIN_V1)) && !isApplied(chunk)) {
         int cx = chunk.getPos().x();
         int cz = chunk.getPos().z();
         if (baked.wonders.affectsChunk(cx, cz) && !isProtectedOrBuilt(baked, cx, cz)) {
            int min = chunk.getMinY();
            int max = chunk.getMaxY();
            BlockState[] before = new BlockState[chunk.getHeight() * 256];
            BlockState[] after = new BlockState[before.length];
            baked.fillBeforeWonders(cx, cz, min, max, (xx, yx, zx, s) -> before[(yx - min) * 256 + zx * 16 + xx] = s);
            baked.fill(cx, cz, min, max, (xx, yx, zx, s) -> after[(yx - min) * 256 + zx * 16 + xx] = s);
            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState water = Blocks.WATER.defaultBlockState();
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
                     BlockState existing = section.getBlockState(x, y & 15, z);
                     if (!existing.hasBlockEntity()) {
                        boolean safeMatch = existing == old || old != air && !next.isAir() && (existing == air || existing == water);
                        if (safeMatch) {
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
            }

            if (changed != 0) {
               EnumSet<Types> maps = chunk.getPersistedStatus().heightmapsAfter();

               for (Types map : maps) {
                  Arrays.fill(chunk.getOrCreateHeightmapUnprimed(map).getRawData(), 0L);
               }

               Heightmap.primeHeightmaps(chunk, maps);
               chunk.setLightCorrect(false);
            }

            chunk.setData(CloverAttachments.CONTINENT_OVERHAUL_V1, true);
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
