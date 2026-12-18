package com.blockclover.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.IOException;
import java.util.List;
import net.minecraft.world.level.ChunkPos;

public final class HagePlanner {
   private HagePlanner() {
   }

   public static int rotX(int x, int z, int rot, int w, int d) {
      return switch (rot & 3) {
         case 1 -> d - 1 - z;
         case 2 -> w - 1 - x;
         case 3 -> z;
         default -> x;
      };
   }

   public static int rotZ(int x, int z, int rot, int w, int d) {
      return switch (rot & 3) {
         case 1 -> x;
         case 2 -> d - 1 - z;
         case 3 -> w - 1 - x;
         default -> z;
      };
   }

   static Long2ObjectOpenHashMap<int[]> cellOffsetsByChunk(HagePlanner.Template t, HagePlanner.Placement p) {
      Long2ObjectOpenHashMap<IntArrayList> groups = new Long2ObjectOpenHashMap();
      int[] blocks = t.blocks();

      for (int offset = 0; offset < blocks.length; offset += 4) {
         int x = p.x() + rotX(blocks[offset], blocks[offset + 2], p.rot(), t.w(), t.d());
         int z = p.z() + rotZ(blocks[offset], blocks[offset + 2], p.rot(), t.w(), t.d());
         ((IntArrayList)groups.computeIfAbsent(ChunkPos.pack(x >> 4, z >> 4), key -> new IntArrayList())).add(offset);
      }

      Long2ObjectOpenHashMap<int[]> result = new Long2ObjectOpenHashMap(groups.size());
      groups.long2ObjectEntrySet().fastForEach(e -> result.put(e.getLongKey(), ((IntArrayList)e.getValue()).toIntArray()));
      return result;
   }

   public static Long2ObjectOpenHashMap<int[]> indexByChunk(List<HagePlanner.Placement> placements) {
      Long2ObjectOpenHashMap<IntArrayList> lists = new Long2ObjectOpenHashMap();

      for (int i = 0; i < placements.size(); i++) {
         HagePlanner.Placement p = placements.get(i);

         for (int cx = p.minX() >> 4; cx <= p.maxX() >> 4; cx++) {
            for (int cz = p.minZ() >> 4; cz <= p.maxZ() >> 4; cz++) {
               ((IntArrayList)lists.computeIfAbsent(ChunkPos.pack(cx, cz), k -> new IntArrayList())).add(i);
            }
         }
      }

      Long2ObjectOpenHashMap<int[]> out = new Long2ObjectOpenHashMap(lists.size());
      lists.long2ObjectEntrySet().fastForEach(e -> out.put(e.getLongKey(), ((IntArrayList)e.getValue()).toIntArray()));
      return out;
   }

   public record Placement(int template, int x, int y, int z, int rot, int minX, int minZ, int maxX, int maxZ) {
      public static HagePlanner.Placement of(int index, HagePlanner.Template t, int x, int y, int z, int rot) {
         int[] b = t.bounds();
         int ax = HagePlanner.rotX(b[0], b[2], rot, t.w(), t.d());
         int az = HagePlanner.rotZ(b[0], b[2], rot, t.w(), t.d());
         int bx = HagePlanner.rotX(b[3], b[5], rot, t.w(), t.d());
         int bz = HagePlanner.rotZ(b[3], b[5], rot, t.w(), t.d());
         return new HagePlanner.Placement(index, x, y, z, rot, x + Math.min(ax, bx), z + Math.min(az, bz), x + Math.max(ax, bx), z + Math.max(az, bz));
      }
   }

   public record Template(String id, int w, int h, int d, int[] bounds, String[] palette, int[] blocks) {
      public static HagePlanner.Template of(String id, JsonObject json, JsonArray terrainEntries) {
         JsonArray bl = json.getAsJsonArray("blocks");
         int omitted = terrainEntries == null ? 0 : terrainEntries.size();
         int[] blocks = new int[bl.size() - 4 * omitted];
         int dst = 0;
         int next = 0;

         for (int src = 0; src < bl.size(); src += 4) {
            if (next < omitted && terrainEntries.get(next).getAsInt() == src / 4) {
               next++;
            } else {
               for (int k = 0; k < 4; k++) {
                  blocks[dst++] = bl.get(src + k).getAsInt();
               }
            }
         }

         return fromMetadata(id, json, blocks);
      }

      static HagePlanner.Template read(String id, JsonReader reader, JsonArray terrainEntries) throws IOException {
         JsonObject metadata = new JsonObject();
         int[] blocks = null;
         reader.beginObject();

         while (reader.hasNext()) {
            String field = reader.nextName();
            switch (field) {
               case "size":
               case "bounds":
               case "palette":
                  metadata.add(field, JsonParser.parseReader(reader));
                  break;
               case "blocks":
                  blocks = readBlocks(reader, terrainEntries);
                  break;
               default:
                  reader.skipValue();
            }
         }

         reader.endObject();
         if (blocks != null && reader.peek() == JsonToken.END_DOCUMENT) {
            return fromMetadata(id, metadata, blocks);
         } else {
            throw new IllegalArgumentException("Invalid Hage template " + id);
         }
      }

      private static int[] readBlocks(JsonReader reader, JsonArray terrainEntries) throws IOException {
         IntArrayList blocks = new IntArrayList();
         int omissions = terrainEntries == null ? 0 : terrainEntries.size();
         int next = 0;
         reader.beginArray();

         for (int index = 0; reader.hasNext(); index++) {
            boolean omit = next < omissions && terrainEntries.get(next).getAsInt() == index;

            for (int i = 0; i < 4; i++) {
               int value = reader.nextInt();
               if (!omit) {
                  blocks.add(value);
               }
            }

            if (omit) {
               next++;
            }
         }

         reader.endArray();
         if (next != omissions) {
            throw new IllegalArgumentException("Invalid terrain omission at " + reader.getPath());
         } else {
            return blocks.toIntArray();
         }
      }

      private static HagePlanner.Template fromMetadata(String id, JsonObject json, int[] blocks) {
         JsonArray size = json.getAsJsonArray("size");
         JsonArray pal = json.getAsJsonArray("palette");
         String[] palette = new String[pal.size()];

         for (int i = 0; i < palette.length; i++) {
            palette[i] = pal.get(i).getAsString();
         }

         int[] bounds = new int[6];
         JsonArray b = json.getAsJsonArray("bounds");

         for (int i = 0; i < 6; i++) {
            bounds[i] = b.get(i).getAsInt();
         }

         return new HagePlanner.Template(id, size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt(), bounds, palette, blocks);
      }
   }
}
