package com.blockclover.worldgen;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class HeadquartersData {
   private final Long2ObjectOpenHashMap<HeadquartersData.Parcel> chunks = new Long2ObjectOpenHashMap();
   private final BlockState[] states;

   HeadquartersData(HageBaked baked) {
      String file = "/data/blockclover/headquarters/world.bin.gz";

      try {
         try (DataInputStream in = new DataInputStream(
               new BufferedInputStream(new GZIPInputStream(Objects.requireNonNull(this.getClass().getResourceAsStream(file), file), 65536))
            )) {
            if (in.readInt() != 1213290289) {
               throw new IOException("Invalid headquarters terrain");
            }

            this.states = new BlockState[in.readUnsignedShort()];

            for (int i = 0; i < this.states.length; i++) {
               this.states[i] = baked.resolve(in.readUTF(), null, Blocks.AIR.defaultBlockState());
            }

            int count = in.readInt();

            for (int i = 0; i < count; i++) {
               long pos = ChunkPos.pack(in.readShort(), in.readShort());
               if (this.chunks.put(pos, new HeadquartersData.Parcel(in)) != null) {
                  throw new IOException("Duplicate headquarters chunk");
               }
            }

            if (in.read() != -1) {
               throw new IOException("Trailing headquarters data");
            }
         }
      } catch (IOException var10) {
         throw new UncheckedIOException(var10);
      }
   }

   HeadquartersData.Parcel chunk(int cx, int cz) {
      return (HeadquartersData.Parcel)this.chunks.get(ChunkPos.pack(cx, cz));
   }

   final class Parcel {
      final short[] floors;
      final short[] tops;
      final short[] support;
      final byte[] flags;
      private final int[] stamps;
      private final int[] start;

      Parcel(DataInputStream in) throws IOException {
         Objects.requireNonNull(HeadquartersData.this);
         super();
         this.floors = new short[256];
         this.tops = new short[256];
         this.support = new short[256];
         this.flags = new byte[256];
         this.start = new int[257];
         int n = in.readInt();
         if (n >= 0 && n <= 98304) {
            this.stamps = new int[n];

            for (int c = 0; c < 256; c++) {
               this.floors[c] = in.readShort();
               this.tops[c] = in.readShort();
               this.support[c] = in.readShort();
               this.flags[c] = in.readByte();
               if (this.tops[c] < 0
                  || this.tops[c] >= HeadquartersData.this.states.length
                  || this.support[c] < 0
                  || this.support[c] >= HeadquartersData.this.states.length) {
                  throw new IOException("Invalid headquarters surface palette");
               }
            }

            int i = 0;

            for (int previous = -1; i < n; i++) {
               int value = in.readInt();
               int pos = value >>> 15;
               if (pos <= previous || (value & 32767) >= HeadquartersData.this.states.length) {
                  throw new IOException("Invalid headquarters cell");
               }

               this.start[(pos >>> 9) + 1]++;
               this.stamps[i] = value;
               previous = pos;
            }

            for (int cx = 1; cx <= 256; cx++) {
               this.start[cx] = this.start[cx] + this.start[cx - 1];
            }
         } else {
            throw new IOException("Invalid headquarters stamp count");
         }
      }

      boolean hasFloor(int c) {
         return (this.flags[c] & 2) == 0;
      }

      boolean allowsDressing(int c) {
         return (this.flags[c] & 1) != 0;
      }

      BlockState surface(int c) {
         return HeadquartersData.this.states[this.tops[c]];
      }

      BlockState underneath(int c) {
         return HeadquartersData.this.states[this.support[c]];
      }

      int stampHeight(int c) {
         return this.start[c] == this.start[c + 1] ? -1 : this.stamps[this.start[c + 1] - 1] >>> 15 & 511;
      }

      BlockState stamp(int c, int y) {
         if (y >= 0 && y <= 383) {
            int target = c * 512 + y;
            int left = this.start[c];
            int right = this.start[c + 1];

            while (left < right) {
               int mid = left + right >>> 1;
               int pos = this.stamps[mid] >>> 15;
               if (pos < target) {
                  left = mid + 1;
               } else {
                  if (pos <= target) {
                     return HeadquartersData.this.states[this.stamps[mid] & 32767];
                  }

                  right = mid;
               }
            }

            return null;
         } else {
            return null;
         }
      }

      void place(HageBaked.Sink sink) {
         for (int value : this.stamps) {
            int pos = value >>> 15;
            int c = pos >>> 9;
            sink.set(c & 15, pos & 511, c >>> 4, HeadquartersData.this.states[value & 32767]);
         }
      }
   }
}
