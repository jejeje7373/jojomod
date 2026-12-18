package com.blockclover.worldgen.map;

import com.blockclover.worldgen.ContinentalBiomes;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.BitSet;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.jspecify.annotations.Nullable;

final class MapBiomePatch {
   private final MapBiomePatch.Pair[] columns = new MapBiomePatch.Pair[16];

   private MapBiomePatch() {
   }

   void rewind(String[] states) {
      for (int i = 0; i < this.columns.length; i++) {
         if (this.columns[i] != null) {
            states[i] = this.columns[i].before.identifier().toString();
         }
      }
   }

   @Nullable
   static MapBiomePatch read(JsonObject json) throws IOException {
      if (json.has("biomes") && !json.getAsJsonArray("biomes").isEmpty()) {
         MapBiomePatch patch = new MapBiomePatch();

         for (JsonElement item : json.getAsJsonArray("biomes")) {
            JsonArray row = item.getAsJsonArray();
            if (row.size() != 4) {
               throw new IOException("Invalid biome transition");
            }

            int x = row.get(0).getAsInt();
            int z = row.get(1).getAsInt();
            if (x < 0 || x >= 4 || z < 0 || z >= 4 || patch.columns[z * 4 + x] != null) {
               throw new IOException("Invalid biome quart column");
            }

            ResourceKey<Biome> before = ResourceKey.create(Registries.BIOME, Identifier.parse(row.get(2).getAsString()));
            ResourceKey<Biome> after = ResourceKey.create(Registries.BIOME, Identifier.parse(row.get(3).getAsString()));
            patch.columns[z * 4 + x] = new MapBiomePatch.Pair(before, after);
         }

         return patch;
      } else {
         return null;
      }
   }

   int applySection(ServerLevel level, LevelChunk chunk, int sectionIndex) {
      if (!(level.getChunkSource().getGenerator().getBiomeSource() instanceof ContinentalBiomes)) {
         chunk.setData(MapChunkState.BIOME_CURSOR, chunk.getSectionsCount());
         chunk.markUnsaved();
         return 0;
      } else {
         Registry<Biome> registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
         LevelChunkSection section = chunk.getSection(sectionIndex);
         PalettedContainerRO<Holder<Biome>> original = section.getBiomes();
         BitSet saved = (BitSet)chunk.getExistingDataOrNull(MapChunkState.BIOME_CONFLICTS);
         BitSet additions = new BitSet();
         int[] changed = new int[]{0};
         section.fillBiomesFromNoise(
            (x, y, z, sampler) -> {
               int column = (z & 3) * 4 + (x & 3);
               int bit = sectionIndex * 64 + (y & 3) * 16 + column;
               Holder<Biome> actual = (Holder<Biome>)original.get(x & 3, y & 3, z & 3);
               MapBiomePatch.Pair pair = this.columns[column];
               if (pair != null && (saved == null || !saved.get(bit))) {
                  if (!actual.is(pair.before)) {
                     additions.set(bit);
                     return actual;
                  } else {
                     Reference<Biome> next = registry.getOrThrow(pair.after);
                     if (!next.equals(actual)) {
                        changed[0]++;
                     }

                     return next;
                  }
               } else {
                  return actual;
               }
            },
            level.getChunkSource().randomState().sampler(),
            chunk.getPos().x() << 2,
            chunk.getSectionYFromSectionIndex(sectionIndex) << 2,
            chunk.getPos().z() << 2
         );
         if (!additions.isEmpty()) {
            if (saved != null) {
               additions.or(saved);
            }

            chunk.setData(MapChunkState.BIOME_CONFLICTS, additions);
         }

         chunk.setData(MapChunkState.BIOME_CURSOR, sectionIndex + 1);
         chunk.markUnsaved();
         return changed[0];
      }
   }

   private record Pair(ResourceKey<Biome> before, ResourceKey<Biome> after) {
   }
}
