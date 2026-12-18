package com.blockclover.worldgen;

import com.blockclover.worldgen.rules.ContinentalTravel;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

public final class HageEasternUpgrade {
   private static final Set<String> VOID_KEYS = Set.of(
      "DataVersion",
      "xPos",
      "yPos",
      "zPos",
      "LastUpdate",
      "InhabitedTime",
      "Status",
      "sections",
      "structures",
      "Heightmaps",
      "isLightOn",
      "block_entities",
      "block_ticks",
      "fluid_ticks",
      "entities",
      "PostProcessing",
      "carving_mask"
   );
   private static final Set<String> SECTION_KEYS = Set.of("Y", "block_states", "biomes", "BlockLight", "SkyLight");

   private HageEasternUpgrade() {
   }

   public static boolean prepare(CompoundTag chunk) {
      int cx = chunk.getIntOr("xPos", Integer.MIN_VALUE);
      int cz = chunk.getIntOr("zPos", Integer.MIN_VALUE);
      boolean western = cx >= -72 && cx < -48;
      boolean eastern = cx >= 48 && cx < 212;
      return (western || eastern) && cz >= -48 && cz < 48 ? requeueVoid(chunk, "minecraft:biomes") : false;
   }

   public static boolean prepareContinentalVoid(CompoundTag chunk) {
      int cx = chunk.getIntOr("xPos", Integer.MIN_VALUE);
      int cz = chunk.getIntOr("zPos", Integer.MIN_VALUE);
      return ContinentalTravel.mask().anyPlayableChunk(cx, cz) && !HageWorld.inRegion(cx << 4, cz << 4)
         ? requeueVoid(chunk, "minecraft:structure_references")
         : false;
   }

   public static boolean witnessedVoid(CompoundTag chunk) {
      if (chunk.contains("neoforge:attachments")) {
         return false;
      } else {
         int cx = chunk.getIntOr("xPos", Integer.MIN_VALUE);
         int cz = chunk.getIntOr("zPos", Integer.MIN_VALUE);
         if (cx < -640 || cx > 450 || cz < -586 || cz > 763) {
            return false;
         } else {
            return cx >= -48 && cx < 48 && cz >= -48 && cz < 48 ? false : pristineVoid(chunk);
         }
      }
   }

   private static boolean pristineVoid(CompoundTag chunk) {
      if (SerializableChunkData.getChunkStatusFromTag(chunk).isOrAfter(ChunkStatus.NOISE)
         && chunk.getLongOr("InhabitedTime", -1L) == 0L
         && !chunk.contains("neoforge:attachments")) {
         for (String name : new String[]{"block_entities", "entities", "block_ticks", "fluid_ticks"}) {
            if (!chunk.getListOrEmpty(name).isEmpty()) {
               return false;
            }
         }

         if (!VOID_KEYS.containsAll(chunk.keySet())) {
            return false;
         } else {
            CompoundTag heights = chunk.getCompoundOrEmpty("Heightmaps");

            for (String namex : heights.keySet()) {
               long[] values = (long[])heights.getLongArray(namex).orElse(null);
               if (values == null) {
                  return false;
               }

               for (long packed : values) {
                  if (packed != 0L) {
                     return false;
                  }
               }
            }

            CompoundTag structures = chunk.getCompoundOrEmpty("structures");
            if (structures.getCompoundOrEmpty("starts").isEmpty() && structures.getCompoundOrEmpty("References").isEmpty()) {
               for (Tag section : chunk.getListOrEmpty("PostProcessing")) {
                  if (!(section instanceof ListTag offsets) || !offsets.isEmpty()) {
                     return false;
                  }
               }

               int seen = 0;

               for (Tag entry : chunk.getListOrEmpty("sections")) {
                  if (!(entry instanceof CompoundTag sectionx)) {
                     return false;
                  }

                  if (!SECTION_KEYS.containsAll(sectionx.keySet())) {
                     return false;
                  }

                  int y = sectionx.getByteOr("Y", (byte)-128);
                  if (sectionx.contains("block_states") || sectionx.contains("biomes") || y >= 0 && y < 16) {
                     CompoundTag blocks = sectionx.getCompoundOrEmpty("block_states");
                     CompoundTag biomeContainer = sectionx.getCompoundOrEmpty("biomes");
                     ListTag palette = blocks.getListOrEmpty("palette");
                     ListTag biomes = biomeContainer.getListOrEmpty("palette");
                     if (y < 0
                        || y >= 16
                        || (seen & 1 << y) != 0
                        || blocks.size() != 1
                        || biomeContainer.size() != 1
                        || palette.size() != 1
                        || !"minecraft:air".equals(palette.getCompoundOrEmpty(0).getStringOr("Name", ""))
                        || biomes.size() != 1
                        || !"blockclover:hage".equals(biomes.getStringOr(0, ""))) {
                        return false;
                     }

                     seen |= 1 << y;
                  }
               }

               return seen == 65535;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static boolean requeueVoid(CompoundTag chunk, String status) {
      if (!pristineVoid(chunk)) {
         return false;
      } else {
         chunk.putString("Status", status);
         chunk.remove("Heightmaps");
         chunk.remove("isLightOn");
         chunk.remove("carving_mask");

         for (Tag entry : chunk.getListOrEmpty("sections")) {
            CompoundTag section = (CompoundTag)entry;
            section.remove("BlockLight");
            section.remove("SkyLight");
         }

         return true;
      }
   }
}
