package com.blockclover.client.block;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

final class HeadquartersSurfaceData {
   private static final String RESOURCE = "/data/blockclover/headquarters/ground-appearance.bin.gz";
   final int sheetCount;
   final String[] blocks;
   private final HeadquartersSurfaceData.Plot[] districts;
   private final int minX;
   private final int minZ;
   private final int width;
   private final int depth;

   private HeadquartersSurfaceData(int sheetCount, String[] blocks, List<HeadquartersSurfaceData.Plot> plots) {
      this.sheetCount = sheetCount;
      this.blocks = blocks;
      this.minX = plots.stream().mapToInt(p -> p.x >> 6).min().orElseThrow();
      this.minZ = plots.stream().mapToInt(p -> p.z >> 6).min().orElseThrow();
      this.width = plots.stream().mapToInt(p -> p.x + p.width - 1 >> 6).max().orElseThrow() - this.minX + 1;
      this.depth = plots.stream().mapToInt(p -> p.z + p.depth - 1 >> 6).max().orElseThrow() - this.minZ + 1;
      this.districts = new HeadquartersSurfaceData.Plot[this.width * this.depth];

      for (HeadquartersSurfaceData.Plot plot : plots) {
         for (int z = plot.z >> 6; z <= plot.z + plot.depth - 1 >> 6; z++) {
            for (int x = plot.x >> 6; x <= plot.x + plot.width - 1 >> 6; x++) {
               int i = (z - this.minZ) * this.width + x - this.minX;
               if (this.districts[i] != null) {
                  throw new IllegalStateException("Overlapping estate appearance districts");
               }

               this.districts[i] = plot;
            }
         }
      }
   }

   HeadquartersSurfaceData.Plot plot(int x, int z) {
      int u = (x >> 6) - this.minX;
      int v = (z >> 6) - this.minZ;
      return u >= 0 && u < this.width && v >= 0 && v < this.depth ? this.districts[v * this.width + u] : null;
   }

   static HeadquartersSurfaceData load() {
      InputStream raw = HeadquartersSurfaceData.class.getResourceAsStream("/data/blockclover/headquarters/ground-appearance.bin.gz");
      if (raw == null) {
         throw new IllegalStateException("Missing /data/blockclover/headquarters/ground-appearance.bin.gz");
      } else {
         try {
            HeadquartersSurfaceData var11;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
               if (in.readInt() != 1213289265) {
                  throw new IOException("Unknown estate ground appearance version");
               }

               int sheets = in.readUnsignedShort();
               String[] palette = new String[in.readUnsignedShort()];

               for (int k = 0; k < palette.length; k++) {
                  palette[k] = in.readUTF();
               }

               int count = in.readUnsignedShort();
               List<HeadquartersSurfaceData.Plot> plots = new ArrayList<>(count);

               for (int i = 0; i < count; i++) {
                  plots.add(new HeadquartersSurfaceData.Plot(in, sheets, palette.length));
               }

               if (in.read() != -1) {
                  throw new IOException("Trailing bytes in estate ground appearance");
               }

               var11 = new HeadquartersSurfaceData(sheets, palette, plots);
            }

            return var11;
         } catch (IOException var9) {
            throw new IllegalStateException("Cannot read /data/blockclover/headquarters/ground-appearance.bin.gz", var9);
         }
      }
   }

   static final class Plot {
      final int x;
      final int z;
      final int width;
      final int depth;
      private final int[] lookup;
      final short[] heights;
      final short[] kinds;
      final int[] tiles;
      final int[] colours;

      Plot(DataInputStream in, int sheets, int palette) throws IOException {
         this.x = in.readInt();
         this.z = in.readInt();
         this.width = in.readUnsignedShort();
         this.depth = in.readUnsignedShort();
         int n = in.readInt();
         if (this.width <= 1024 && this.depth <= 1024 && n >= 0 && n <= this.width * this.depth) {
            this.lookup = new int[this.width * this.depth];
            this.heights = new short[n];
            this.kinds = new short[n];
            this.tiles = new int[n];
            this.colours = new int[n * 4];
            int k = 0;

            while (k < n) {
               int column = in.readInt();
               if (column >= 0 && column < this.lookup.length && this.lookup[column] == 0) {
                  this.lookup[column] = k + 1;
                  this.heights[k] = in.readShort();
                  this.kinds[k] = in.readShort();
                  this.tiles[k] = in.readInt();
                  if (this.kinds[k] >= 0 && this.kinds[k] < palette && this.tiles[k] >= 0 && this.tiles[k] < sheets * 1024) {
                     for (int c = 0; c < 4; c++) {
                        this.colours[k * 4 + c] = 0xFF000000 | in.readUnsignedShort() << 8 | in.readUnsignedByte();
                     }

                     k++;
                     continue;
                  }

                  throw new IOException("Invalid ground sprite");
               }

               throw new IOException("Invalid estate column");
            }
         } else {
            throw new IOException("Invalid estate bounds");
         }
      }

      int cell(int worldX, int y, int worldZ, int kind) {
         int u = worldX - this.x;
         int v = worldZ - this.z;
         if (u >= 0 && u < this.width && v >= 0 && v < this.depth) {
            int cell = this.lookup[v * this.width + u] - 1;
            return cell >= 0 && this.heights[cell] == y && this.kinds[cell] == kind ? cell : -1;
         } else {
            return -1;
         }
      }
   }
}
