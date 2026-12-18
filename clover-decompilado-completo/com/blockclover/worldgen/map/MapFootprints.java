package com.blockclover.worldgen.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

final class MapFootprints {
   final MapFootprints.Box[] boxes;
   private final BlockState[] before;
   private final BlockState[] after;
   private final int[] writtenAt;

   private MapFootprints(JsonObject json, List<BlockState> palette, List<MapManifest.Run> runs) throws IOException {
      JsonArray bounds = json.getAsJsonArray("bounds");
      if (!json.has("guards")) {
         throw new IOException("Missing previous official building footprint");
      } else {
         this.boxes = new MapFootprints.Box[bounds.size()];
         int size = 0;

         for (int i = 0; i < this.boxes.length; i++) {
            JsonArray box = bounds.get(i).getAsJsonArray();
            int x = num(box, 0);
            int y = num(box, 1);
            int z = num(box, 2);
            int endX = num(box, 3);
            int endY = num(box, 4);
            int endZ = num(box, 5);
            if (x < 0 || endX > 15 || endX < x || y < 0 || endY >= 656 || endY < y || z < 0 || endZ > 15 || endZ < z) {
               throw new IOException("Bad map footprint bounds");
            }

            BitSet cells = new BitSet();

            for (int yy = y; yy <= endY; yy++) {
               for (int zz = z; zz <= endZ; zz++) {
                  int start = yy * 256 + zz * 16;
                  cells.set(start + x, start + endX + 1);
               }
            }

            this.boxes[i] = new MapFootprints.Box(x, y, z, endX - x + 1, endY - y + 1, endZ - z + 1, cells);
            size = Math.max(size, cells.length());
         }

         this.before = new BlockState[size];
         this.after = new BlockState[size];
         this.writtenAt = new int[size];

         for (JsonElement item : json.getAsJsonArray("guards")) {
            JsonArray guard = item.getAsJsonArray();
            int x = num(guard, 0);
            int z = num(guard, 1);
            int low = num(guard, 2);
            int high = num(guard, 3);
            if (x < 0 || x > 15 || z < 0 || z > 15 || low < 0 || high >= 656 || high < low) {
               throw new IOException("Bad map interior run");
            }

            BlockState state = palette.get(num(guard, 4));

            for (int y = low; y <= high; y++) {
               int bit = y * 256 + z * 16 + x;
               if (bit >= size) {
                  throw new IOException("Map interior guard outside bounds");
               }

               this.before[bit] = state;
            }
         }

         for (int i = 0; i < runs.size(); i++) {
            MapManifest.Run run = runs.get(i);

            for (int y = run.low(); y <= run.high(); y++) {
               int bit = y * 256 + run.z() * 16 + run.x();
               if (bit < size) {
                  this.writtenAt[bit] = (i << 10) + y - run.low();
                  this.after[bit] = run.after();
               }
            }
         }
      }
   }

   static MapFootprints read(JsonObject json, List<BlockState> palette, List<MapManifest.Run> runs) throws IOException {
      return json.has("bounds") && !json.getAsJsonArray("bounds").isEmpty() ? new MapFootprints(json, palette, runs) : null;
   }

   private static int num(JsonArray a, int i) {
      return a.get(i).getAsInt();
   }

   boolean changedByPlayer(LevelChunk chunk, int bit, int cursor, BitSet priorConflicts) {
      BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + (bit & 15), bit >> 8, chunk.getPos().getMinBlockZ() + (bit >> 4 & 15));
      if (!MapChunkState.contains(chunk, MapChunkState.EDITS, pos) && (priorConflicts == null || !priorConflicts.get(bit))) {
         BlockState actual = chunk.getBlockState(pos);
         return !CloverMapUpdates.matchesOfficial(actual, this.expected(bit, cursor))
            ? true
            : actual.hasBlockEntity() && !CloverMapUpdates.pristine(chunk, pos, actual);
      } else {
         return true;
      }
   }

   BlockState expected(int bit, int cursor) {
      BlockState state = this.after[bit] != null && this.writtenAt[bit] < cursor ? this.after[bit] : this.before[bit];
      return state == null ? Blocks.AIR.defaultBlockState() : state;
   }

   record Box(int x, int y, int z, int width, int height, int depth, BitSet cells) {
      int size() {
         return this.width * this.height * this.depth;
      }

      int at(int i) {
         return this.y + i / (this.width * this.depth) << 8 | this.z + i / this.width % this.depth << 4 | this.x + i % this.width;
      }
   }
}
