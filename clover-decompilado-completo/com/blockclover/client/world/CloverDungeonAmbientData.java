package com.blockclover.client.world;

import com.blockclover.worldgen.CloverFirstDungeon;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;

final class CloverDungeonAmbientData {
   static final int STRIDE = 40;
   static final int WATER = 0;
   static final int POOL = 1;
   static final int FALLS = 2;
   static final int MOTES = 3;
   static final int GLINTS = 4;
   static final int HALO = 5;
   static final String[] WET_IDS = new String[]{
      "", "dungeon_mana_stream", "dungeon_water_deep", "dungeon_water_sheet", "dungeon_water_sheet_mid", "dungeon_water_sheet_dim", "dungeon_waterfall"
   };
   final ByteBuffer data;
   final int[] wetKeys;
   final byte[] wetKinds;
   final int falls;
   final int[] counts = new int[6];
   final List<CloverDungeonAmbientData.Batch> batches;

   static int x(int key) {
      return key >>> 16;
   }

   static int y(int key) {
      return (key >>> 9 & 127) - 64;
   }

   static int z(int key) {
      return key & 511;
   }

   static int key(BlockPos p) {
      int x = CloverFirstDungeon.ORIGIN_Z - 1 - p.getZ();
      int z = p.getX() - CloverFirstDungeon.ORIGIN_X;
      int y = p.getY() - CloverFirstDungeon.ORIGIN_Y;
      return x >= 0 && x < 172 && z >= 0 && z < 346 && y >= -64 && y < 64 ? x << 16 | y + 64 << 9 | z : -1;
   }

   int wet(int key) {
      if (key < 0) {
         return 0;
      } else {
         int i = Arrays.binarySearch(this.wetKeys, key);
         return i < 0 ? 0 : this.wetKinds[i];
      }
   }

   CloverDungeonAmbientData(InputStream stream) throws IOException {
      GZIPInputStream gzip = new GZIPInputStream(stream);

      try {
         this.data = ByteBuffer.wrap(gzip.readNBytes(33554432)).order(ByteOrder.LITTLE_ENDIAN);
         if (gzip.read() != -1) {
            throw new IOException("Dungeon ambient exceeds the resource bound");
         }
      } catch (Throwable var18) {
         try {
            gzip.close();
         } catch (Throwable var17) {
            var18.addSuppressed(var17);
         }

         throw var18;
      }

      gzip.close();
      if (this.data.getInt() != 876822852) {
         throw new IOException("Unknown dungeon ambient layout");
      } else {
         int n = this.data.getInt();
         if (n >= 1 && n <= 300000) {
            this.wetKeys = new int[n];
            this.wetKinds = new byte[n];

            for (int i = 0; i < n; i++) {
               this.wetKeys[i] = this.data.getInt();
               this.wetKinds[i] = this.data.get();
            }

            this.falls = this.data.getInt();

            for (int i = 0; i < this.counts.length; i++) {
               this.counts[i] = this.data.getInt();
            }

            LinkedHashMap<Long, CloverDungeonAmbientData.Batch> groups = new LinkedHashMap<>();

            for (int type = 0; type < this.counts.length; type++) {
               int bytes = (type <= 2 ? 4 : 1) * 40;
               if (this.counts[type] < 0 || this.counts[type] > this.data.remaining() / (4 + bytes)) {
                  throw new IOException("Invalid ambient batch size");
               }

               for (int i = 0; i < this.counts[type]; i++) {
                  int offset = this.data.position();
                  int key = this.data.getInt();
                  int x = x(key);
                  int y = y(key);
                  int z = z(key);
                  int cx = CloverFirstDungeon.ORIGIN_X + z >> 4;
                  int cz = CloverFirstDungeon.ORIGIN_Z - 1 - x >> 4;
                  long id = (long)type << 56 | (long)(cx & 16777215) << 24 | cz & 16777215;
                  CloverDungeonAmbientData.Batch group = groups.get(id);
                  if (group == null) {
                     group = new CloverDungeonAmbientData.Batch(type, cx, cz);
                     groups.put(id, group);
                  }

                  group.add(offset, x, y, z);
                  this.data.position(this.data.position() + bytes);
               }
            }

            if (this.data.hasRemaining()) {
               throw new IOException("Trailing dungeon ambient data");
            } else {
               this.batches = new ArrayList<>(groups.values());
            }
         } else {
            throw new IOException("Invalid dungeon water cell count");
         }
      }
   }

   static final class Batch {
      final int type;
      final int cx;
      final int cz;
      int[] offsets = new int[32];
      int size;
      float x0 = Float.MAX_VALUE;
      float y0 = Float.MAX_VALUE;
      float z0 = Float.MAX_VALUE;
      float x1 = -Float.MAX_VALUE;
      float y1 = -Float.MAX_VALUE;
      float z1 = -Float.MAX_VALUE;

      Batch(int type, int x, int z) {
         this.type = type;
         this.cx = x;
         this.cz = z;
      }

      void add(int offset, int x, int y, int z) {
         if (this.size == this.offsets.length) {
            this.offsets = Arrays.copyOf(this.offsets, this.size * 2);
         }

         this.offsets[this.size++] = offset;
         this.x0 = Math.min(this.x0, (float)(x - 5));
         this.y0 = Math.min(this.y0, (float)(y - 4));
         this.z0 = Math.min(this.z0, (float)(z - 5));
         this.x1 = Math.max(this.x1, (float)(x + 6));
         this.y1 = Math.max(this.y1, (float)(y + 5));
         this.z1 = Math.max(this.z1, (float)(z + 6));
      }
   }
}
