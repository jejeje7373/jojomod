package com.blockclover.worldgen;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.zip.DataFormatException;
import java.util.zip.GZIPInputStream;
import java.util.zip.Inflater;

final class CloverCapitalArchitectureData {
   static final String ROOT = "/data/blockclover/capital/architecture/";
   static final int NONE = Integer.MIN_VALUE;
   private final Map<Long, CloverCapitalArchitectureData.Slice> chunks = new HashMap<>();
   private final AtomicReferenceArray<CloverCapitalArchitectureData.Cached> cache = new AtomicReferenceArray<>(256);
   final int[] bounds = new int[6];
   final String[] palette;
   private final boolean[] heightRelevant;

   CloverCapitalArchitectureData(CloverCapitalArchitectureData.Resources files) {
      try {
         try (DataInputStream in = new DataInputStream(new GZIPInputStream(files.open("index.bin.gz")))) {
            if (in.readInt() != 1128354353) {
               throw new IOException("Invalid capital architecture index");
            }

            for (int i = 0; i < this.bounds.length; i++) {
               this.bounds[i] = in.readInt();
            }

            for (int i = 0; i < 3; i++) {
               if (this.bounds[i] > this.bounds[i + 3]) {
                  throw new IOException("Inverted capital bounds");
               }
            }

            this.palette = new String[in.readUnsignedShort() + 1];
            this.heightRelevant = new boolean[this.palette.length];
            if (this.palette.length < 2 || this.palette.length > 4096) {
               throw new IOException("Capital architecture palette size");
            }

            for (int ix = 1; ix < this.palette.length; ix++) {
               this.palette[ix] = in.readUTF();
               this.heightRelevant[ix] = !this.palette[ix].startsWith("minecraft:light[");
            }

            int groups = in.readUnsignedShort();

            for (int g = 0; g < groups; g++) {
               String name = in.readUTF();
               if (!name.matches("r-?[0-9]+_-?[0-9]+\\.bin")) {
                  throw new IOException("Invalid capital region name");
               }

               byte[] data;
               try (InputStream region = files.open(name)) {
                  data = region.readAllBytes();
               }

               int count = in.readUnsignedShort();
               int expectedOffset = 0;

               for (int ix = 0; ix < count; ix++) {
                  long key = key(in.readShort(), in.readShort());
                  int pos = in.readInt();
                  int length = in.readInt();
                  int raw = in.readInt();
                  if (pos != expectedOffset || length < 1 || length > data.length - pos || raw < 11 || raw > 1600000) {
                     throw new IOException("Invalid capital chunk record in " + name);
                  }

                  if (this.chunks.put(key, new CloverCapitalArchitectureData.Slice(data, pos, length, raw)) != null) {
                     throw new IOException("Duplicate capital chunk");
                  }

                  expectedOffset += length;
               }

               if (expectedOffset != data.length) {
                  throw new IOException("Capital region length mismatch: " + name);
               }
            }

            if (in.read() != -1) {
               throw new IOException("Trailing capital architecture index");
            }
         }
      } catch (IOException var19) {
         throw new UncheckedIOException(var19);
      }
   }

   static CloverCapitalArchitectureData load() {
      return new CloverCapitalArchitectureData(
         name -> Objects.requireNonNull(
            CloverCapitalArchitectureData.class.getResourceAsStream("/data/blockclover/capital/architecture/" + name),
            "/data/blockclover/capital/architecture/" + name
         )
      );
   }

   private static long key(int cx, int cz) {
      return (long)cx << 32 | cz & 4294967295L;
   }

   boolean contains(int cx, int cz) {
      return this.chunks.containsKey(key(cx, cz));
   }

   CloverCapitalArchitectureData.Chunk chunk(int cx, int cz) {
      long key = key(cx, cz);
      int slot = cx * 40503 + cz * 34283 & 0xFF;
      CloverCapitalArchitectureData.Cached entry = this.cache.get(slot);
      if (entry != null && entry.key == key) {
         return entry.chunk;
      } else {
         CloverCapitalArchitectureData.Slice compressed = this.chunks.get(key);
         if (compressed == null) {
            return null;
         } else {
            CloverCapitalArchitectureData.Chunk result = this.decode(compressed);
            this.cache.set(slot, new CloverCapitalArchitectureData.Cached(key, result));
            return result;
         }
      }
   }

   private CloverCapitalArchitectureData.Chunk decode(CloverCapitalArchitectureData.Slice slice) {
      Inflater inflater = new Inflater(true);

      CloverCapitalArchitectureData.Chunk var13;
      try {
         inflater.setInput(slice.data, slice.offset, slice.length);
         byte[] raw = new byte[slice.rawLength];
         int used = 0;

         while (used < raw.length) {
            int read = inflater.inflate(raw, used, raw.length - used);
            if (read == 0) {
               throw new IOException("Truncated capital chunk stream");
            }

            used += read;
         }

         if (!inflater.finished() || inflater.getBytesRead() != slice.length) {
            throw new IOException("Capital chunk length mismatch");
         }

         var13 = new CloverCapitalArchitectureData.Chunk(raw, this.heightRelevant);
      } catch (DataFormatException var10) {
         throw new IllegalStateException("Invalid compressed capital architecture", var10);
      } catch (IOException var11) {
         throw new UncheckedIOException(var11);
      } finally {
         inflater.end();
      }

      return var13;
   }

   private record Cached(long key, CloverCapitalArchitectureData.Chunk chunk) {
   }

   static final class Chunk {
      final int[] columns = new int[257];
      final int[] spans;
      private final short[] tops = new short[256];

      Chunk(byte[] raw, boolean[] heightRelevant) throws IOException {
         try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw))) {
            Arrays.fill(this.tops, (short)-1);
            int count = in.readUnsignedShort();
            if (count < 1 || count > 256 || raw.length < 2 + 3 * count || (raw.length - 2 - 3 * count) % 6 != 0) {
               throw new IOException("Invalid capital column count");
            }

            this.spans = new int[(raw.length - 2 - 3 * count) / 6];
            int written = 0;
            int prev = -1;

            for (int c = 0; c < count; c++) {
               int col = in.readUnsignedByte();
               int n = in.readUnsignedShort();
               int last = -1;
               if (col <= prev || n < 1 || n > this.spans.length - written) {
                  throw new IOException("Invalid capital span directory");
               }

               Arrays.fill(this.columns, prev + 1, col + 1, written);

               for (int j = 0; j < n; j++) {
                  int start = in.readUnsignedShort();
                  int end = in.readUnsignedShort();
                  int palette = in.readUnsignedShort();
                  if (start <= last || end < start || end >= 1024 || palette < 1 || palette >= heightRelevant.length) {
                     throw new IOException("Invalid capital architecture span");
                  }

                  this.spans[written++] = start | end << 10 | palette << 20;
                  if (heightRelevant[palette]) {
                     this.tops[col] = (short)end;
                  }

                  last = end;
               }

               prev = col;
            }

            Arrays.fill(this.columns, prev + 1, 257, written);
            if (written != this.spans.length || in.read() != -1) {
               throw new EOFException("Incomplete capital chunk");
            }
         }
      }

      int stateAt(int col, int y) {
         int low = this.columns[col];
         int high = this.columns[col + 1] - 1;

         while (low <= high) {
            int mid = low + high >>> 1;
            int span = this.spans[mid];
            if (y < (span & 1023)) {
               high = mid - 1;
            } else {
               if (y <= (span >>> 10 & 1023)) {
                  return span >>> 20;
               }

               low = mid + 1;
            }
         }

         return 0;
      }

      int topAt(int col) {
         return this.tops[col] < 0 ? Integer.MIN_VALUE : this.tops[col];
      }
   }

   @FunctionalInterface
   interface Resources {
      InputStream open(String var1) throws IOException;
   }

   private record Slice(byte[] data, int offset, int length, int rawLength) {
   }
}
