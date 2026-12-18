package com.blockclover.worldgen;

import com.blockclover.registry.CloverAttachments;
import java.util.Arrays;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate.Sampler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class CloverCapitalUpgrade {
   public static final int RELEASED_HEIGHT = 384;
   private static final BlockState AIR = Blocks.AIR.defaultBlockState();

   private CloverCapitalUpgrade() {
   }

   public static void markGenerated(HageBaked baked, ChunkAccess chunk) {
      if (chunk.getMinY() == 0 && chunk.getHeight() >= 656 && baked.affectsCapitalChunk(chunk.getPos().x(), chunk.getPos().z())) {
         chunk.setData(CloverAttachments.ROYAL_CAPITAL_V1, true);
      }
   }

   public static void prepare(ServerLevel level, CompoundTag tag) {
      ChunkStatus status = SerializableChunkData.getChunkStatusFromTag(tag);
      if (status.isOrAfter(ChunkStatus.BIOMES)) {
         CompoundTag flags = tag.getCompoundOrEmpty("neoforge:attachments");
         if (!flags.contains("blockclover:map_revision")) {
            boolean previous = flags.getCompoundOrEmpty("blockclover:continent_terrain_v1").getBooleanOr("done", false);
            boolean certifiedVoid = flags.contains("blockclover:map_former_void");
            boolean physical = previous || ContinentalUpgrade.mayMigrateLegacyTag(tag);
            boolean fillUpperFromRegional = previous || !physical && !status.isOrAfter(ChunkStatus.NOISE);
            boolean extended = level.getMinY() == 0 && level.getHeight() > 384 && extendUpperSections(level, tag, fillUpperFromRegional, previous);
            if ((certifiedVoid || physical && !previous)
               && level.getMinY() == 0
               && level.getChunkSource().getGenerator().getBiomeSource() instanceof ContinentalBiomes) {
               ContinentalBiomes.fillMissingLegacyBiomes(tag, level.getMaxSectionY() + 1);
            }

            if (extended) {
               tag.remove("Heightmaps");
               tag.remove("isLightOn");

               for (Tag value : tag.getListOrEmpty("sections")) {
                  if (value instanceof CompoundTag section) {
                     section.remove("SkyLight");
                     section.remove("BlockLight");
                  }
               }
            }
         }
      }
   }

   private static boolean extendUpperSections(ServerLevel level, CompoundTag tag, boolean fillUpper, boolean copyTopSaved) {
      int first = 24;
      int end = level.getMaxSectionY() + 1;
      ListTag sections = tag.getListOrEmpty("sections");
      CompoundTag[] high = new CompoundTag[end - first];
      Tag savedTopBiomes = null;

      for (Tag item : sections) {
         if (item instanceof CompoundTag section) {
            int y = section.getByteOr("Y", (byte)-1);
            if (copyTopSaved && y == first - 1 && section.contains("biomes")) {
               savedTopBiomes = section.get("biomes");
            }

            if (y >= first && y < end) {
               high[y - first] = section;
            }
         }
      }

      boolean changed = false;
      Tag upperBiomes = null;

      for (int yx = first; yx < end; yx++) {
         CompoundTag section = high[yx - first];
         if (section == null || !section.contains("biomes")) {
            changed = true;
            if (fillUpper && level.getChunkSource().getGenerator().getBiomeSource() instanceof ContinentalBiomes source) {
               if (upperBiomes == null) {
                  if (savedTopBiomes != null) {
                     upperBiomes = savedTopBiomes;
                  } else {
                     PalettedContainerFactory factory = level.palettedContainerFactory();
                     PalettedContainer<Holder<Biome>> container = factory.createForBiomes();
                     int qx = tag.getIntOr("xPos", 0) << 2;
                     int qz = tag.getIntOr("zPos", 0) << 2;
                     Sampler sampler = level.getChunkSource().randomState().sampler();

                     for (int z = 0; z < 4; z++) {
                        for (int x = 0; x < 4; x++) {
                           Holder<Biome> biome = source.getNoiseBiome(qx + x, first * 4, qz + z, sampler);

                           for (int qy = 0; qy < 4; qy++) {
                              container.set(x, qy, z, biome);
                           }
                        }
                     }

                     upperBiomes = (Tag)factory.biomeContainerCodec().encodeStart(NbtOps.INSTANCE, container).getOrThrow();
                  }
               }

               if (section == null) {
                  section = new CompoundTag();
                  section.putByte("Y", (byte)yx);
                  sections.add(section);
               }

               section.put("biomes", upperBiomes.copy());
            }
         }
      }

      if (upperBiomes != null) {
         tag.put("sections", sections);
      }

      return changed;
   }

   public static void repairDecoded(ServerLevel level, ProtoChunk decoded) {
      if (level.dimension() == HageWorld.LEVEL
         && level.getChunkSource().getGenerator() instanceof HageChunkGenerator
         && decoded.getPersistedStatus().isOrAfter(ChunkStatus.NOISE)) {
         ChunkAccess chunk = (ChunkAccess)(decoded instanceof ImposterProtoChunk wrapper ? wrapper.getWrapped() : decoded);
         if (chunk.getMinY() == 0
            && chunk.getHeight() >= 656
            && Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.CONTINENT_TERRAIN_V1))
            && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.ROYAL_CAPITAL_V1))) {
            int cx = chunk.getPos().x();
            int cz = chunk.getPos().z();
            HageBaked baked = HageWorldgen.baked().getNow(null);
            if (baked != null && baked.affectsCapitalChunk(cx, cz)) {
               int min = chunk.getMinY();
               int max = chunk.getMaxY();
               CloverCapitalUpgrade.Snapshot before = new CloverCapitalUpgrade.Snapshot(min, chunk.getSectionsCount());
               CloverCapitalUpgrade.Snapshot after = new CloverCapitalUpgrade.Snapshot(min, chunk.getSectionsCount());
               baked.fillBeforeCapital(cx, cz, min, Math.min(max, 383), before);
               baked.fillBeforeDungeon(cx, cz, min, max, after);
               boolean changed = false;

               for (int i = 0; i < before.sections.length; i++) {
                  BlockState[] original = before.sections[i];
                  BlockState[] replacement = after.sections[i];
                  if (!Arrays.equals((Object[])original, (Object[])replacement)) {
                     LevelChunkSection section = chunk.getSection(i);

                     for (int cell = 0; cell < 4096; cell++) {
                        BlockState old = original != null && original[cell] != null ? original[cell] : AIR;
                        BlockState next = replacement != null && replacement[cell] != null ? replacement[cell] : AIR;
                        if (old != next && !old.hasBlockEntity()) {
                           int x = cell & 15;
                           int y = cell >>> 8;
                           int z = cell >>> 4 & 15;
                           if (section.getBlockState(x, y, z) == old) {
                              section.setBlockState(x, y, z, next, false);
                              if (next.hasBlockEntity()) {
                                 BlockPos pos = new BlockPos((cx << 4) + x, min + (i << 4) + y, (cz << 4) + z);
                                 BlockEntity entity = HageBaked.blockEntity(pos, next);
                                 if (entity != null) {
                                    chunk.setBlockEntity(entity);
                                 }
                              }

                              changed = true;
                           }
                        }
                     }
                  }
               }

               if (changed) {
                  EnumSet<Types> types = chunk.getPersistedStatus().heightmapsAfter();

                  for (Types type : types) {
                     Arrays.fill(chunk.getOrCreateHeightmapUnprimed(type).getRawData(), 0L);
                  }

                  Heightmap.primeHeightmaps(chunk, types);
                  chunk.setLightCorrect(false);
               }

               chunk.setData(CloverAttachments.ROYAL_CAPITAL_V1, true);
               chunk.setData(CloverAttachments.CAPITAL_TREES_V1, true);
               chunk.markUnsaved();
            }
         }
      }
   }

   private static final class Snapshot implements HageBaked.Sink {
      final int min;
      final BlockState[][] sections;

      Snapshot(int min, int sectionCount) {
         this.min = min;
         this.sections = new BlockState[sectionCount][];
      }

      @Override
      public void set(int x, int y, int z, BlockState state) {
         int i = y - this.min >>> 4;
         if (this.sections[i] == null) {
            if (state == CloverCapitalUpgrade.AIR) {
               return;
            }

            this.sections[i] = new BlockState[4096];
         }

         this.sections[i][(y & 15) << 8 | z << 4 | x] = state == CloverCapitalUpgrade.AIR ? null : state;
      }
   }
}
