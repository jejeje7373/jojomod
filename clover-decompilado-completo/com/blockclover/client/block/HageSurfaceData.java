package com.blockclover.client.block;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.zip.GZIPInputStream;

final class HageSurfaceData {
   private static final String RESOURCE = "/data/blockclover/hage/world/appearance.bin.gz";
   final int x0;
   final int z0;
   final int width;
   final int depth;
   final String[] groundBlocks;
   final String[] plantBlocks;
   final int[] grainCounts;
   final int roadCount;
   private final short[] heights;
   final byte[] ground;
   final byte[] blades;
   final byte[][] transforms;
   final int[] surface;
   final int[] colours;

   private HageSurfaceData(DataInputStream input) throws IOException {
      int version = input.readInt();
      boolean packed = version == 1212237619;
      if (!packed && version != 1212237618) {
         throw new IOException("Unknown Hage surface appearance format");
      } else {
         this.x0 = input.readInt();
         this.z0 = input.readInt();
         this.width = input.readInt();
         this.depth = input.readInt();
         int mixed = input.readInt();
         this.roadCount = input.readInt();
         this.groundBlocks = new String[input.readInt()];
         this.plantBlocks = new String[input.readInt()];
         this.grainCounts = new int[this.groundBlocks.length];

         for (int i = 0; i < this.groundBlocks.length; i++) {
            this.groundBlocks[i] = input.readUTF();
            this.grainCounts[i] = input.readUnsignedByte();
         }

         for (int i = 0; i < this.plantBlocks.length; i++) {
            this.plantBlocks[i] = input.readUTF();
         }

         int n = Math.multiplyExact(this.width, this.depth);
         this.heights = new short[n];
         ByteBuffer buffer = ByteBuffer.allocate(65536);
         short height = 0;
         int first = 0;

         while (first < n) {
            int end = Math.min(n, first + buffer.capacity() / 2);
            input.readFully(buffer.array(), 0, (end - first) * 2);
            buffer.rewind();

            while (first < end) {
               height = (short)((packed ? height : 0) + buffer.getShort());
               this.heights[first++] = height;
            }
         }

         this.ground = new byte[n];
         this.blades = new byte[n];
         input.readFully(this.ground);
         input.readFully(this.blades);
         this.transforms = new byte[5][n];
         if (packed) {
            this.readPlacement(input);
         } else {
            for (byte[] component : this.transforms) {
               input.readFully(component);
            }
         }

         this.surface = new int[n];
         this.colours = new int[mixed * 4];
         first = 0;
         int firstx = 0;

         while (firstx < mixed) {
            int end = Math.min(mixed, firstx + buffer.capacity() / 16);
            input.readFully(buffer.array(), 0, (end - firstx) * 16);
            buffer.rewind();

            while (firstx < end) {
               first = (packed ? first : 0) + buffer.getInt();
               this.surface[first] = firstx + 1;
               int base = 4 * firstx++;

               for (int k = 0; k < 4; k++) {
                  this.colours[base + k] = 0xFF000000 | Short.toUnsignedInt(buffer.getShort()) << 8 | Byte.toUnsignedInt(buffer.get());
               }

               if (packed) {
                  if (base > 0) {
                     this.colours[base] = addRgb(this.colours[base], this.colours[base - 3]);
                     this.colours[base + 3] = addRgb(this.colours[base + 3], this.colours[base - 2]);
                  }

                  this.colours[base + 1] = addRgb(this.colours[base + 1], this.colours[base]);
                  this.colours[base + 2] = addRgb(this.colours[base + 2], this.colours[base + 3]);
               }
            }
         }

         for (int k = 0; k < this.roadCount; k++) {
            this.surface[input.readInt()] = ~k;
         }

         if (input.read() != -1) {
            throw new IOException("Trailing bytes in Hage surface appearance");
         }
      }
   }

   private static int addRgb(int residual, int previous) {
      int rb = (residual & 16711935) + (previous & 16711935) & 16711935;
      int green = (residual & 0xFF00) + (previous & 0xFF00) & 0xFF00;
      return 0xFF000000 | rb | green;
   }

   private void readPlacement(DataInputStream input) throws IOException {
      int fixed = input.readInt();
      short[] sine = new short[16384];

      for (int i = 0; i < sine.length; i++) {
         sine[i] = input.readShort();
      }

      int active = 0;

      for (byte blade : this.blades) {
         if (moves(blade, fixed)) {
            active++;
         }
      }

      for (byte[] component : this.transforms) {
         input.readFully(component, 0, active);
      }

      for (int i = this.blades.length - 1; i >= 0; i--) {
         if (!moves(this.blades[i], fixed)) {
            for (byte[] component : this.transforms) {
               component[i] = 0;
            }
         } else {
            int x = this.x0 + i % this.width;
            int z = this.z0 + i / this.width;
            int key = x * 668265261 ^ z * 374761393;
            int angle = noise(key, 4211) >>> 18;
            double scale = (0.96 + 0.18 * fraction(key, 4212)) * 110.0 / 16384.0;
            this.transforms[0][i] = (byte)(this.transforms[0][--active] + Math.round((fraction(key, 4213) - 0.5) * 122.88));
            this.transforms[1][i] = (byte)(this.transforms[1][active] + Math.round((fraction(key, 4214) - 0.5) * 122.88));
            this.transforms[2][i] = (byte)(this.transforms[2][active] + Math.round(scale * sine[angle + 4096 & 16383]));
            this.transforms[3][i] = (byte)(this.transforms[3][active] + Math.round(scale * sine[angle]));
            this.transforms[4][i] = (byte)(this.transforms[4][active] + Math.round((0.23 * fraction(key, 4215) - 0.13) * 256.0));
         }
      }
   }

   private static boolean moves(byte blade, int fixed) {
      return blade != 0 && Byte.toUnsignedInt(blade) - 1 >>> 5 != fixed;
   }

   private static double fraction(int key, int salt) {
      return Integer.toUnsignedLong(noise(key, salt)) / 4.2949673E9F;
   }

   private static int noise(int key, int salt) {
      int h = key ^ salt * -1640531535;
      h = (h ^ h >>> 15) * -2048144789;
      h = (h ^ h >>> 13) * -1028477387;
      return h ^ h >>> 16;
   }

   static HageSurfaceData load() {
      try {
         HageSurfaceData var2;
         try (
            InputStream stream = Objects.requireNonNull(
               HageSurfaceData.class.getResourceAsStream("/data/blockclover/hage/world/appearance.bin.gz"), "/data/blockclover/hage/world/appearance.bin.gz"
            );
            DataInputStream input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream, 65536), 65536));
         ) {
            var2 = new HageSurfaceData(input);
         }

         return var2;
      } catch (IOException var8) {
         throw new UncheckedIOException("Could not load Hage surface appearance", var8);
      }
   }

   int cell(int x, int y, int z) {
      int dx = x - this.x0;
      int dz = z - this.z0;
      if (dx >= 0 && dz >= 0 && dx < this.width && dz < this.depth) {
         int i = dz * this.width + dx;
         return this.heights[i] == y ? i : -1;
      } else {
         return -1;
      }
   }
}
