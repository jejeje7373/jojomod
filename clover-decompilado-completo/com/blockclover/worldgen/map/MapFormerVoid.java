package com.blockclover.worldgen.map;

import com.blockclover.worldgen.ContinentalBiomes;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class MapFormerVoid {
   static final String PENDING = "pending";
   private static final int HEIGHT = 656;
   private static final BlockState AIR = Blocks.AIR.defaultBlockState();

   private MapFormerVoid() {
   }

   static MapManifest.Patch prepare(MapManifest index, MapManifest.Entry target) {
      int cx = target.cx();
      int cz = target.cz();
      HageBaked baked = HageWorldgen.baked().join();
      BlockState[] cells = new BlockState[167936];
      Arrays.fill(cells, AIR);
      baked.fill(cx, cz, 0, 655, (x, y, z, state) -> cells[(z * 16 + x) * 656 + y] = state);
      String[] biome = biomeColumns(baked, cx, cz);

      for (MapManifest.Entry later : index.chunks.getOrDefault(ChunkPos.pack(cx, cz), List.of()).reversed()) {
         if (later.release().version() <= target.release().version()) {
            break;
         }

         MapManifest.Patch patch = MapManifest.read(later);

         for (MapManifest.Run run : patch.runs().reversed()) {
            int column = (run.z() * 16 + run.x()) * 656;
            Arrays.fill(cells, column + run.low(), column + run.high() + 1, run.before());
         }

         if (patch.biomes() != null) {
            patch.biomes().rewind(biome);
         }
      }

      List<MapManifest.Run> runs = new ArrayList<>();

      for (int c = 0; c < 256; c++) {
         int base = c * 656;
         int y = 0;

         while (y < 656) {
            int low = y;
            BlockState next = cells[base + y++];

            while (y < 656 && cells[base + y] == next) {
               y++;
            }

            if (next != AIR) {
               runs.add(new MapManifest.Run(c & 15, c >> 4, low, y - 1, AIR, next, false, null, null));
            }
         }
      }

      JsonArray columns = new JsonArray();

      for (int c = 0; c < biome.length; c++) {
         if (!biome[c].equals("blockclover:hage")) {
            JsonArray row = new JsonArray();
            row.add(c & 3);
            row.add(c >> 2);
            row.add("blockclover:hage");
            row.add(biome[c]);
            columns.add(row);
         }
      }

      JsonObject json = new JsonObject();
      json.add("biomes", columns);

      try {
         return MapManifest.patch(runs, !runs.isEmpty(), false, null, MapBiomePatch.read(json));
      } catch (IOException var13) {
         throw new IllegalStateException("Invalid continental biome recipe", var13);
      }
   }

   private static String[] biomeColumns(HageBaked baked, int cx, int cz) {
      String[] result = new String[16];

      for (int c = 0; c < 16; c++) {
         String region = baked.continent.travel().regionAt(cx * 16 + (c & 3) * 4 + 2, cz * 16 + (c >> 2) * 4 + 2);
         result[c] = ContinentalBiomes.biomeIdForRegion(region);
      }

      return result;
   }
}
