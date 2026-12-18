package com.blockclover.worldgen;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.GZIPInputStream;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class ContinentalWondersData {
   private static final String RESOURCE = "/data/blockclover/continent/wonders.bin.gz";
   private static final int MAGIC = 1129792561;
   private final BlockState[] palette;
   private final String[] paletteNames;
   private final List<ContinentalWondersData.Wonder> wonders;
   private final Long2ObjectOpenHashMap<ContinentalWondersData.Chunk> chunks;

   ContinentalWondersData(HageBaked baked) {
      try {
         try (InputStream raw = ContinentalWondersData.class.getResourceAsStream("/data/blockclover/continent/wonders.bin.gz")) {
            if (raw == null) {
               throw new IllegalStateException("Missing baked continental wonders resource: /data/blockclover/continent/wonders.bin.gz");
            }

            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
               int magic = in.readInt();
               if (magic != 1129792561) {
                  throw new IOException("Unexpected continental wonders magic: 0x" + Integer.toHexString(magic));
               }

               int palLen = in.readUnsignedShort();
               this.palette = new BlockState[palLen];
               this.paletteNames = new String[palLen];

               for (int i = 0; i < palLen; i++) {
                  String name = readStr(in);
                  this.paletteNames[i] = name;
                  this.palette[i] = baked.resolve(name, null, Blocks.AIR.defaultBlockState());
               }

               int wonderCount = in.readUnsignedShort();
               List<ContinentalWondersData.Wonder> meta = new ArrayList<>(wonderCount);

               for (int i = 0; i < wonderCount; i++) {
                  String id = readStr(in);
                  String region = readStr(in);
                  int x = in.readInt();
                  int y = in.readInt();
                  int z = in.readInt();
                  int minX = in.readInt();
                  int minY = in.readInt();
                  int minZ = in.readInt();
                  int maxX = in.readInt();
                  int maxY = in.readInt();
                  int maxZ = in.readInt();
                  meta.add(new ContinentalWondersData.Wonder(id, region, x, y, z, minX, minY, minZ, maxX, maxY, maxZ));
               }

               this.wonders = Collections.unmodifiableList(meta);
               int chunkCount = in.readInt();
               this.chunks = new Long2ObjectOpenHashMap(Math.max(16, chunkCount * 4 / 3 + 1));

               for (int i = 0; i < chunkCount; i++) {
                  int cx = in.readShort();
                  int cz = in.readShort();
                  int boxCount = in.readUnsignedShort();
                  byte[] xz = new byte[boxCount * 2];
                  short[] yy = new short[boxCount * 2];
                  byte[] state = new byte[boxCount];

                  for (int b = 0; b < boxCount; b++) {
                     xz[b * 2] = in.readByte();
                     xz[b * 2 + 1] = in.readByte();
                     yy[b * 2] = in.readShort();
                     yy[b * 2 + 1] = in.readShort();
                     state[b] = in.readByte();
                  }

                  this.chunks.put(ChunkPos.pack(cx, cz), new ContinentalWondersData.Chunk(boxCount, xz, yy, state));
               }
            }
         }
      } catch (IOException var24) {
         throw new UncheckedIOException("Failed to load continental wonders archive /data/blockclover/continent/wonders.bin.gz", var24);
      }
   }

   private static String readStr(DataInputStream in) throws IOException {
      int len = in.readUnsignedShort();
      byte[] bytes = in.readNBytes(len);
      if (bytes.length != len) {
         throw new IOException("Truncated UTF-8 string in continental wonders archive");
      } else {
         return new String(bytes, StandardCharsets.UTF_8);
      }
   }

   public boolean affectsChunk(int cx, int cz) {
      return this.chunks.containsKey(ChunkPos.pack(cx, cz));
   }

   public ContinentalWondersData.Chunk chunk(int cx, int cz) {
      return (ContinentalWondersData.Chunk)this.chunks.get(ChunkPos.pack(cx, cz));
   }

   public List<ContinentalWondersData.Wonder> wonders() {
      return this.wonders;
   }

   public ContinentalWondersData.Wonder find(String id) {
      for (ContinentalWondersData.Wonder w : this.wonders) {
         if (w.id().equals(id)) {
            return w;
         }
      }

      return null;
   }

   public int chunkCount() {
      return this.chunks.size();
   }

   public int paletteSize() {
      return this.palette.length;
   }

   public List<String> paletteNames() {
      return List.of(this.paletteNames);
   }

   public void place(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      ContinentalWondersData.Chunk c = (ContinentalWondersData.Chunk)this.chunks.get(ChunkPos.pack(cx, cz));
      if (c != null) {
         for (int i = 0; i < c.count; i++) {
            int y0 = Math.max(minY, c.yy[i * 2]);
            int y1 = Math.min(maxY, c.yy[i * 2 + 1]);
            if (y1 >= y0) {
               int xPack = c.xz[i * 2] & 255;
               int zPack = c.xz[i * 2 + 1] & 255;
               int lx0 = xPack >>> 4;
               int lx1 = xPack & 15;
               int lz0 = zPack >>> 4;
               int lz1 = zPack & 15;
               BlockState st = this.palette[c.state[i] & 255];

               for (int lz = lz0; lz <= lz1; lz++) {
                  for (int lx = lx0; lx <= lx1; lx++) {
                     for (int y = y0; y <= y1; y++) {
                        out.set(lx, y, lz, st);
                     }
                  }
               }
            }
         }
      }
   }

   public BlockState stateAt(ContinentalWondersData.Chunk c, int siteColumn, int y) {
      if (c != null && y <= c.top[siteColumn]) {
         int lx = siteColumn & 15;
         int lz = siteColumn >>> 4;

         for (int i = c.count - 1; i >= 0; i--) {
            if (y >= c.yy[i * 2] && y <= c.yy[i * 2 + 1]) {
               int xPack = c.xz[i * 2] & 255;
               if (lx >= xPack >>> 4 && lx <= (xPack & 15)) {
                  int zPack = c.xz[i * 2 + 1] & 255;
                  if (lz >= zPack >>> 4 && lz <= (zPack & 15)) {
                     return this.palette[c.state[i] & 255];
                  }
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public BlockState stateAt(int x, int y, int z) {
      ContinentalWondersData.Chunk c = (ContinentalWondersData.Chunk)this.chunks.get(ChunkPos.pack(x >> 4, z >> 4));
      return this.stateAt(c, (z & 15) << 4 | x & 15, y);
   }

   public static final class Chunk {
      final int count;
      final byte[] xz;
      final short[] yy;
      final byte[] state;
      final short[] top;

      Chunk(int count, byte[] xz, short[] yy, byte[] state) {
         this.count = count;
         this.xz = xz;
         this.yy = yy;
         this.state = state;
         this.top = new short[256];
         Arrays.fill(this.top, (short)-1);

         for (int i = 0; i < count; i++) {
            int xPack = xz[i * 2] & 255;
            int zPack = xz[i * 2 + 1] & 255;
            int lx0 = xPack >>> 4;
            int lx1 = xPack & 15;
            int lz0 = zPack >>> 4;
            int lz1 = zPack & 15;
            short y1 = yy[i * 2 + 1];

            for (int lz = lz0; lz <= lz1; lz++) {
               int row = lz << 4;

               for (int lx = lx0; lx <= lx1; lx++) {
                  int col = row | lx;
                  if (y1 > this.top[col]) {
                     this.top[col] = y1;
                  }
               }
            }
         }
      }

      public int topAt(int siteColumn) {
         return this.top[siteColumn];
      }

      public int boxCount() {
         return this.count;
      }
   }

   public record Wonder(String id, String region, int x, int y, int z, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
   }
}
