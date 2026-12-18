package com.blockclover.worldgen;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

public final class ContinentalTerrain {
   private static final String ROOT = "/data/blockclover/continent/";
   private static final int SHIFT = 6;
   private static final int SIDE = 64;
   private static final int CELLS = 4096;
   private static final int PLANES = 9;
   private static final int CACHE_SIZE = 256;
   public static final int DRY = -1;
   public static final int OUTSIDE_HEIGHT = -64;
   private final int minX;
   private final int maxX;
   private final int minZ;
   private final int maxZ;
   private final int firstX;
   private final int firstZ;
   private final int width;
   private final int depth;
   private final String[] materials;
   private final String[] regions;
   private final String[] lots;
   private final String[] trails;
   private final Map<String, String> blocks;
   private final ContinentalTerrain.TravelMask travel;
   private final ContinentalTerrain.Slice[] archive;
   private final ContinentalTerrain.Page empty;
   private final AtomicReferenceArray<ContinentalTerrain.Page> cache = new AtomicReferenceArray<>(256);
   private final Object[] locks = new Object[32];

   private ContinentalTerrain() throws IOException {
      int stripes;
      try (DataInputStream in = open("index.bin")) {
         header(in, 1129595953);
         this.minX = in.readInt();
         this.maxX = in.readInt();
         this.minZ = in.readInt();
         this.maxZ = in.readInt();
         if (this.minX > this.maxX || this.minZ > this.maxZ || in.readUnsignedShort() != 6) {
            throw new IOException("Invalid survey extent");
         }

         stripes = in.readUnsignedShort();
         this.firstX = this.minX >> 6;
         this.firstZ = this.minZ >> 6;
         this.width = (this.maxX >> 6) - this.firstX + 1;
         this.depth = (this.maxZ >> 6) - this.firstZ + 1;
         if (this.width > 1024 || this.depth > 1024 || stripes != (this.depth + 3) / 4) {
            throw new IOException("Invalid survey stripes");
         }

         this.materials = table(in);
         String[] blockIds = table(in);
         if (blockIds.length != this.materials.length) {
            throw new IOException("Invalid survey surface palette");
         }

         Map<String, String> mapping = new HashMap<>();

         for (int i = 0; i < this.materials.length; i++) {
            if (!blockIds[i].isEmpty()) {
               mapping.put(this.materials[i], blockIds[i]);
            }
         }

         this.blocks = Map.copyOf(mapping);
         this.regions = table(in);
         this.lots = table(in);
         this.trails = table(in);
         if (in.read() != -1) {
            throw new IOException("Unexpected survey header data");
         }
      }

      this.travel = ContinentalTerrain.TravelMask.load();
      this.archive = new ContinentalTerrain.Slice[Math.multiplyExact(this.width, this.depth)];

      for (int s = 0; s < stripes; s++) {
         String name = "r" + (s < 10 ? "00" : (s < 100 ? "0" : "")) + s + ".bin";

         try (DataInputStream in = open(name)) {
            byte[] packed = in.readAllBytes();
            ByteBuffer row = ByteBuffer.wrap(packed);
            int format = row.remaining() >= 8 ? row.getInt() : 0;
            if (format != 1129334577 && format != 1129334578) {
               throw new IOException("Invalid survey archive " + name);
            }

            int count = row.getInt();
            if (count < 0 || count > this.width * 4) {
               throw new IOException("Invalid page count in " + name);
            }

            for (int j = 0; j < count; j++) {
               if (row.remaining() < 8) {
                  throw new IOException("Truncated page header in " + name);
               }

               int tx = row.getShort() - this.firstX;
               int tz = row.getShort() - this.firstZ;
               int length = row.getInt();
               if (tx < 0 || tx >= this.width || tz < 0 || tz >= this.depth || tz / 4 != s || length < 1 || length > row.remaining()) {
                  throw new IOException("Invalid page extent in " + name);
               }

               int ix = tz * this.width + tx;
               if (this.archive[ix] != null) {
                  throw new IOException("Duplicate page in " + name);
               }

               this.archive[ix] = new ContinentalTerrain.Slice(packed, row.position(), length);
               row.position(row.position() + length);
            }

            if (row.hasRemaining()) {
               throw new IOException("Unexpected trailing data in " + name);
            }
         }
      }

      this.empty = new ContinentalTerrain.Page(-1, new byte[36864]);

      for (int ix = 0; ix < this.locks.length; ix++) {
         this.locks[ix] = new Object();
      }
   }

   public static ContinentalTerrain load() {
      try {
         return new ContinentalTerrain();
      } catch (IOException var1) {
         throw new UncheckedIOException("Cannot load the continental block survey", var1);
      }
   }

   public int minX() {
      return this.minX;
   }

   public int maxX() {
      return this.maxX;
   }

   public int minZ() {
      return this.minZ;
   }

   public int maxZ() {
      return this.maxZ;
   }

   public ContinentalTerrain.TravelMask travel() {
      return this.travel;
   }

   public Map<String, String> materialBlocks() {
      return this.blocks;
   }

   public String blockForMaterial(String material) {
      return material == null ? null : this.blocks.get(material);
   }

   public ContinentalTerrain.Column sample(int x, int z) {
      return this.page(x, z).sample(x, z);
   }

   public ContinentalTerrain.Page page(int x, int z) {
      int tx = (x >> 6) - this.firstX;
      int tz = (z >> 6) - this.firstZ;
      if (tx >= 0 && tx < this.width && tz >= 0 && tz < this.depth) {
         int i = tz * this.width + tx;
         ContinentalTerrain.Slice source = this.archive[i];
         if (source == null) {
            return this.empty;
         } else {
            int slot = tx * 31 + tz * 73 & 0xFF;
            ContinentalTerrain.Page previous = this.cache.get(slot);
            if (previous != null && previous.index == i) {
               return previous;
            } else {
               synchronized (this.locks[slot & this.locks.length - 1]) {
                  previous = this.cache.get(slot);
                  if (previous != null && previous.index == i) {
                     return previous;
                  } else {
                     byte[] data = new byte[36864];
                     boolean compact = source.bytes[3] == 50;
                     int mask = compact ? source.bytes[source.offset] & 255 : 255;
                     int stored = 1 + Integer.bitCount(mask);
                     int skip = compact ? 10 - stored : 0;
                     if (skip >= source.length) {
                        throw new IllegalStateException("Truncated continental page at " + tx + "," + tz);
                     } else {
                        Inflater decoder = new Inflater(true);

                        try {
                           decoder.setInput(source.bytes, source.offset + skip, source.length - skip);
                           int n = decoder.inflate(data);
                           if (n != stored * 4096 || !decoder.finished() || decoder.getRemaining() != 0) {
                              throw new IllegalStateException("Invalid continental page length at " + tx + "," + tz);
                           }
                        } catch (DataFormatException var23) {
                           throw new IllegalStateException("Damaged continental terrain page", var23);
                        } finally {
                           decoder.end();
                        }

                        if (compact) {
                           int literals = source.offset + skip;

                           for (int p = 8; p > 0; p--) {
                              if ((mask & 1 << p - 1) == 0) {
                                 Arrays.fill(data, p * 4096, (p + 1) * 4096, source.bytes[--literals]);
                              } else if (--stored != p) {
                                 System.arraycopy(data, stored * 4096, data, p * 4096, 4096);
                              }
                           }

                           for (int k = 64; k < 4096; k += 64) {
                              data[k] += data[k - 64];
                           }
                        }

                        for (int j = 0; j < 64; j++) {
                           int start = j * 64;

                           for (int k = start + 1; k < start + 64; k++) {
                              data[k] += data[k - 1];
                           }
                        }

                        ContinentalTerrain.Page result = new ContinentalTerrain.Page(i, data);
                        this.cache.set(slot, result);
                        return result;
                     }
                  }
               }
            }
         }
      } else {
         return this.empty;
      }
   }

   private static DataInputStream open(String file) throws IOException {
      InputStream in = ContinentalTerrain.class.getResourceAsStream("/data/blockclover/continent/" + file);
      if (in == null) {
         throw new IOException("Missing continental survey resource " + file);
      } else {
         return new DataInputStream(new BufferedInputStream(in, 16384));
      }
   }

   private static void header(DataInputStream in, int expected) throws IOException {
      if (in.readInt() != expected) {
         throw new IOException("Unknown continental survey version");
      }
   }

   private static String[] table(DataInputStream in) throws IOException {
      int size = in.readUnsignedShort();
      if (size >= 1 && size <= 128) {
         String[] result = new String[size];

         for (int i = 0; i < size; i++) {
            byte[] bytes = new byte[in.readUnsignedShort()];
            in.readFully(bytes);
            result[i] = new String(bytes, StandardCharsets.UTF_8);
         }

         return result;
      } else {
         throw new IOException("Invalid continental palette size");
      }
   }

   private static String name(String[] names, int i) {
      return i == 0 ? null : names[i];
   }

   public record Column(int height, int water, String material, String region, boolean protectedGround, String lot, String trail, int vegetationByte) {
      public boolean outside() {
         return "outside".equals(this.region);
      }
   }

   public final class Page {
      private final int index;
      private final byte[] data;

      private Page(int index, byte[] data) {
         Objects.requireNonNull(ContinentalTerrain.this);
         super();
         this.index = index;
         this.data = data;
      }

      private int get(int plane, int x, int z) {
         return this.data[plane * 4096 + (z & 63) * 64 + (x & 63)] & 0xFF;
      }

      public int height(int x, int z) {
         return (this.get(0, x, z) | this.get(1, x, z) << 8) - 64;
      }

      public int water(int x, int z) {
         return (this.get(2, x, z) | this.get(3, x, z) << 8) - 1;
      }

      public String material(int x, int z) {
         return ContinentalTerrain.name(ContinentalTerrain.this.materials, this.get(4, x, z));
      }

      public String region(int x, int z) {
         return ContinentalTerrain.this.regions[this.get(5, x, z) & 127];
      }

      public boolean protectedGround(int x, int z) {
         return (this.get(5, x, z) & 128) != 0;
      }

      public boolean outside(int x, int z) {
         return this.get(5, x, z) == 0;
      }

      public String lot(int x, int z) {
         return ContinentalTerrain.name(ContinentalTerrain.this.lots, this.get(6, x, z));
      }

      public String trail(int x, int z) {
         return ContinentalTerrain.name(ContinentalTerrain.this.trails, this.get(7, x, z));
      }

      public int vegetationByte(int x, int z) {
         return this.get(8, x, z);
      }

      public ContinentalTerrain.Column sample(int x, int z) {
         return new ContinentalTerrain.Column(
            this.height(x, z),
            this.water(x, z),
            this.material(x, z),
            this.region(x, z),
            this.protectedGround(x, z),
            this.lot(x, z),
            this.trail(x, z),
            this.vegetationByte(x, z)
         );
      }
   }

   private record Slice(byte[] bytes, int offset, int length) {
   }

   public static final class TravelMask {
      private final int firstZ;
      private final short[][] spans;
      private final byte[][] owners;
      private final String[] names;
      private static volatile ContinentalTerrain.TravelMask instance;

      private TravelMask(DataInputStream in) throws IOException {
         ContinentalTerrain.header(in, 1129598257);
         this.names = ContinentalTerrain.table(in);
         if (!"outside".equals(this.names[0])) {
            throw new IOException("Invalid exterior region");
         } else {
            this.firstZ = in.readInt();
            int rows = in.readInt();
            if (rows >= 1 && rows <= 65536) {
               this.spans = new short[rows][];
               this.owners = new byte[rows][];

               for (int i = 0; i < rows; i++) {
                  int count = in.readUnsignedShort();
                  short[] edges = new short[count * 2];
                  byte[] regions = new byte[count];
                  int previous = -32768;

                  for (int j = 0; j < count; j++) {
                     short left = in.readShort();
                     short right = in.readShort();
                     int region = in.readUnsignedByte();
                     if (left < previous || right <= left || region < 1 || region >= this.names.length) {
                        throw new IOException("Invalid travel span at Z " + (this.firstZ + i));
                     }

                     edges[j * 2] = left;
                     edges[j * 2 + 1] = right;
                     regions[j] = (byte)region;
                     previous = right;
                  }

                  this.spans[i] = edges;
                  this.owners[i] = regions;
               }

               if (in.read() != -1) {
                  throw new IOException("Unexpected travel mask data");
               }
            } else {
               throw new IOException("Invalid travel mask extent");
            }
         }
      }

      public static ContinentalTerrain.TravelMask load() {
         ContinentalTerrain.TravelMask ready = instance;
         if (ready != null) {
            return ready;
         } else {
            synchronized (ContinentalTerrain.TravelMask.class) {
               if (instance == null) {
                  instance = read();
               }

               return instance;
            }
         }
      }

      private static ContinentalTerrain.TravelMask read() {
         try {
            ContinentalTerrain.TravelMask var1;
            try (DataInputStream in = ContinentalTerrain.open("travel.bin")) {
               var1 = new ContinentalTerrain.TravelMask(in);
            }

            return var1;
         } catch (IOException var5) {
            throw new UncheckedIOException("Cannot load the continental travel mask", var5);
         }
      }

      private int ownerAt(int x, int z) {
         int row = z - this.firstZ;
         if (row >= 0 && row < this.spans.length) {
            short[] bounds = this.spans[row];
            int j = firstTouch(bounds, x);
            return j < this.owners[row].length && bounds[j * 2] <= x ? this.owners[row][j] & 0xFF : 0;
         } else {
            return 0;
         }
      }

      public String regionAt(int x, int z) {
         return this.names[this.ownerAt(x, z)];
      }

      public boolean contains(int x, int z) {
         return this.ownerAt(x, z) != 0;
      }

      public boolean anyPlayableChunk(int chunkX, int chunkZ) {
         long wx = chunkX * 16L;
         long wz = chunkZ * 16L;
         if (wx <= 32767L && wx + 15L >= -32768L && wz < (long)this.firstZ + this.spans.length && wz + 15L >= this.firstZ) {
            for (int i = Math.max(0, (int)wz - this.firstZ); i < Math.min(this.spans.length, (int)wz - this.firstZ + 16); i++) {
               short[] b = this.spans[i];
               int j = firstTouch(b, (int)wx) * 2;
               if (j < b.length && b[j] < wx + 16L) {
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      }

      private static int firstTouch(short[] edges, int x) {
         int lo = 0;
         int hi = edges.length / 2;

         while (lo < hi) {
            int mid = lo + hi >>> 1;
            if (edges[mid * 2 + 1] <= x) {
               lo = mid + 1;
            } else {
               hi = mid;
            }
         }

         return lo;
      }
   }
}
