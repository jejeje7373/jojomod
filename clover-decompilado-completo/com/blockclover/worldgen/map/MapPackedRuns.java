package com.blockclover.worldgen.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import net.minecraft.world.level.block.state.BlockState;

final class MapPackedRuns {
   private static final int HEIGHT = 656;

   private MapPackedRuns() {
   }

   static MapManifest.Patch read(JsonObject group, int cx, int cz, List<BlockState> palette) throws IOException {
      if (group.get("packed").getAsInt() != 1) {
         throw new IOException("Invalid map region version");
      } else {
         JsonObject item = group.getAsJsonObject("chunks").getAsJsonObject(cx + "," + cz);
         if (item == null) {
            throw new IOException("Map region lacks requested chunk");
         } else {
            JsonArray pairs = group.getAsJsonArray("pairs");
            ByteArrayInputStream bytes = new ByteArrayInputStream(Base64.getDecoder().decode(item.get("data").getAsString()));
            List<MapManifest.Run> runs = new ArrayList<>();
            boolean terrain = false;
            boolean furniture = false;
            int end = 0;

            while (bytes.available() > 0) {
               int start = end + unsigned(bytes);
               int high = start + unsigned(bytes);
               int column = start / 656;
               if (start < end || high < start || column >= 256 || high / 656 != column) {
                  throw new IOException("Invalid map region span");
               }

               JsonArray pair = pairs.get(unsigned(bytes)).getAsJsonArray();
               BlockState before = palette.get(pair.get(0).getAsInt());
               BlockState after = palette.get(pair.get(1).getAsInt());
               runs.add(new MapManifest.Run(column & 15, column >> 4, start % 656, high % 656, before, after, false, null, null));
               if (before != after) {
                  if (!before.hasBlockEntity() && !after.hasBlockEntity()) {
                     terrain = true;
                  } else {
                     furniture = true;
                  }
               }

               end = high + 1;
            }

            return MapManifest.patch(runs, terrain, furniture, null, MapBiomePatch.read(item));
         }
      }
   }

   private static int unsigned(ByteArrayInputStream stream) throws IOException {
      int value = 0;

      for (int shift = 0; shift <= 21; shift += 7) {
         int next = stream.read();
         if (next < 0) {
            throw new IOException("Truncated map region varint");
         }

         value |= (next & 127) << shift;
         if ((next & 128) == 0) {
            return value;
         }
      }

      throw new IOException("Oversized map region varint");
   }
}
