package com.blockclover.worldgen;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class CloverCapitalTerrain {
   private static final int SIDE = 64;
   private static final int CELLS = 4096;
   private static final int CACHE_SIZE = 128;
   private final CloverCapitalTerrain.Page[] pages;
   private final BlockState[] states;
   private final int x0;
   private final int z0;
   private final int width;
   private final int depth;
   private final AtomicReferenceArray<CloverCapitalTerrain.Decoded> cache = new AtomicReferenceArray<>(128);
   private final Object[] locks = new Object[32];

   static CloverCapitalTerrain load(HageBaked baked) {
      String file = "/data/blockclover/capital/terrain.bin";

      try {
         CloverCapitalTerrain var3;
         try (DataInputStream in = new DataInputStream(
               new BufferedInputStream(Objects.requireNonNull(CloverCapitalTerrain.class.getResourceAsStream(file), file), 65536)
            )) {
            var3 = new CloverCapitalTerrain(in, baked);
         }

         return var3;
      } catch (IOException var7) {
         throw new UncheckedIOException(var7);
      }
   }

   private CloverCapitalTerrain(DataInputStream in, HageBaked baked) throws IOException {
      if (in.readInt() != 1128485937) {
         throw new IOException("Invalid Royal Capital terrain archive");
      } else {
         int paletteSize = in.readUnsignedShort();
         if (paletteSize != 0 && paletteSize <= 4096) {
            this.states = new BlockState[paletteSize];

            for (int i = 0; i < paletteSize; i++) {
               String id = in.readUTF();
               this.states[i] = baked.resolve(id, null, Blocks.AIR.defaultBlockState());
               if (this.states[i].isAir()) {
                  throw new IOException("Missing Royal Capital ground block " + id);
               }
            }

            int count = in.readInt();
            if (count > 0 && count <= 16384) {
               int[] xs = new int[count];
               int[] zs = new int[count];
               CloverCapitalTerrain.Page[] input = new CloverCapitalTerrain.Page[count];
               int firstX = Integer.MAX_VALUE;
               int lastX = Integer.MIN_VALUE;
               int firstZ = firstX;
               int lastZ = lastX;
               int ix = 0;

               while (ix < count) {
                  int x = xs[ix] = in.readShort();
                  int z = zs[ix] = in.readShort();
                  int mask = in.readUnsignedShort();
                  int n = in.readUnsignedShort();
                  if (mask != 0 && n != 0 && n <= 256) {
                     short[] palette = new short[n];

                     for (int p = 0; p < n; p++) {
                        int state = in.readUnsignedShort();
                        if (state >= this.states.length) {
                           throw new IOException("Invalid Royal Capital state " + state);
                        }

                        palette[p] = (short)state;
                     }

                     int length = in.readInt();
                     if (length >= 1 && length <= 36864) {
                        byte[] packed = in.readNBytes(length);
                        if (packed.length != length) {
                           throw new IOException("Truncated Royal Capital terrain");
                        }

                        input[ix] = new CloverCapitalTerrain.Page(mask, palette, packed);
                        firstX = Math.min(firstX, x);
                        lastX = Math.max(lastX, x);
                        firstZ = Math.min(firstZ, z);
                        lastZ = Math.max(lastZ, z);
                        ix++;
                        continue;
                     }

                     throw new IOException("Invalid compressed capital page length");
                  }

                  throw new IOException("Invalid Royal Capital page");
               }

               if (in.read() != -1) {
                  throw new IOException("Trailing Royal Capital ground data");
               } else {
                  this.x0 = firstX;
                  this.z0 = firstZ;
                  this.width = lastX - this.x0 + 1;
                  this.depth = lastZ - this.z0 + 1;
                  if ((long)this.width * this.depth > 65536L) {
                     throw new IOException("Invalid Royal Capital page bounds");
                  } else {
                     this.pages = new CloverCapitalTerrain.Page[this.width * this.depth];

                     for (int ixx = 0; ixx < count; ixx++) {
                        int index = (zs[ixx] - this.z0) * this.width + xs[ixx] - this.x0;
                        if (this.pages[index] != null) {
                           throw new IOException("Duplicate Royal Capital page");
                        }

                        this.pages[index] = input[ixx];
                     }

                     for (int ixx = 0; ixx < this.locks.length; ixx++) {
                        this.locks[ixx] = new Object();
                     }
                  }
               }
            } else {
               throw new IOException("Invalid Royal Capital ground coverage");
            }
         } else {
            throw new IOException("Invalid Royal Capital ground palette");
         }
      }
   }

   private int index(int px, int pz) {
      return px >= this.x0 && px < this.x0 + this.width && pz >= this.z0 && pz < this.z0 + this.depth ? (pz - this.z0) * this.width + px - this.x0 : -1;
   }

   public boolean hasChunk(int cx, int cz) {
      int index = this.index(cx >> 2, cz >> 2);
      return index >= 0 && this.pages[index] != null ? (this.pages[index].chunkMask & 1 << (cz & 3) * 4 + (cx & 3)) != 0 : false;
   }

   public CloverCapitalTerrain.Column column(int x, int z) {
      int index = this.index(x >> 6, z >> 6);
      if (index >= 0 && this.pages[index] != null) {
         CloverCapitalTerrain.Page page = this.pages[index];
         if ((page.chunkMask & 1 << (z >> 4 & 3) * 4 + (x >> 4 & 3)) == 0) {
            return null;
         } else {
            byte[] bytes = this.decoded(index, page);
            int c = (z & 63) * 64 + (x & 63);
            int height = ((bytes[c + 4096] & 255) << 8 | bytes[c] & 255) - 1;
            if (height < 0) {
               return null;
            } else {
               int water = ((bytes[c + 12288] & 255) << 8 | bytes[c + 8192] & 255) - 1;
               return new CloverCapitalTerrain.Column(
                  height,
                  water,
                  this.states[page.palette[bytes[c + 16384] & 255]],
                  this.states[page.palette[bytes[c + 20480] & 255]],
                  bytes[c + 24576] & 255,
                  bytes[c + 28672] != 0
               );
            }
         }
      } else {
         return null;
      }
   }

   private byte[] decoded(int index, CloverCapitalTerrain.Page page) {
      int slot = index & 127;
      CloverCapitalTerrain.Decoded item = this.cache.get(slot);
      if (item != null && item.index == index) {
         return item.bytes;
      } else {
         synchronized (this.locks[slot & this.locks.length - 1]) {
            item = this.cache.get(slot);
            if (item != null && item.index == index) {
               return item.bytes;
            } else {
               byte[] result = new byte[32768];
               Inflater decoder = new Inflater(true);

               try {
                  decoder.setInput(page.packed);
                  int count = decoder.inflate(result);
                  if (count != result.length || !decoder.finished() || decoder.getRemaining() != 0) {
                     throw new IllegalStateException("Incomplete Royal Capital terrain page " + index);
                  }
               } catch (DataFormatException var14) {
                  throw new IllegalStateException("Corrupt Royal Capital terrain page " + index, var14);
               } finally {
                  decoder.end();
               }

               for (byte var18 = 0; var18 < result.length; var18 += 64) {
                  for (int k = var18 + 1; k < var18 + 64; k++) {
                     result[k] += result[k - 1];
                  }
               }

               this.cache.set(slot, new CloverCapitalTerrain.Decoded(index, result));
               return result;
            }
         }
      }
   }

   public record Column(int height, int water, BlockState top, BlockState under, int sideDepth, boolean allowsDressing) {
      public boolean cleared() {
         return true;
      }
   }

   private record Decoded(int index, byte[] bytes) {
   }

   private record Page(int chunkMask, short[] palette, byte[] packed) {
   }
}
