package com.blockclover.worldgen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class CloverFirstDungeon {
   public static final int ORIGIN_X;
   public static final int ORIGIN_Y;
   public static final int ORIGIN_Z;
   public static final BlockPos ENTRANCE;
   public static final BlockPos GATE_OUTSIDE;
   public static final BlockPos GATE_INSIDE;
   public static final BlockPos SCROLL;
   static final BlockPos GATE_MIN;
   static final BlockPos GATE_MAX;
   private static final String RESOURCE = "/data/blockclover/first_dungeon/frontier.bin.gz";
   private final Map<Long, CloverCapitalArchitectureData.Chunk> chunks = new HashMap<>();
   private final BlockState[] palette;
   public final int minX;
   public final int minY;
   public final int minZ;
   public final int maxX;
   public final int maxY;
   public final int maxZ;

   private static BlockPos position(JsonObject data, String name) {
      return (BlockPos)BlockPos.CODEC.parse(JsonOps.INSTANCE, data.get(name)).getOrThrow();
   }

   static void validateGate() {
      if (GATE_OUTSIDE.getX() >= GATE_MIN.getX() || GATE_INSIDE.getX() <= GATE_MAX.getX()) {
         throw new IllegalArgumentException("First Dungeon gate must have one destination on either side");
      }
   }

   public static BlockPos block(int u, int y, int v) {
      return new BlockPos(ORIGIN_X + v, ORIGIN_Y + y, ORIGIN_Z - 1 - u);
   }

   public static Vec3 point(double u, double y, double v) {
      return new Vec3(ORIGIN_X + v, ORIGIN_Y + y, ORIGIN_Z - u);
   }

   public static Vec3 local(double x, double y, double z) {
      return new Vec3(ORIGIN_Z - z, y - ORIGIN_Y, x - ORIGIN_X);
   }

   CloverFirstDungeon(HageBaked baked) {
      try {
         try (DataInputStream in = new DataInputStream(
               new BufferedInputStream(
                  new GZIPInputStream(
                     Objects.requireNonNull(
                        CloverFirstDungeon.class.getResourceAsStream("/data/blockclover/first_dungeon/frontier.bin.gz"),
                        "/data/blockclover/first_dungeon/frontier.bin.gz"
                     )
                  )
               )
            )) {
            if (in.readInt() != 1178879793 || in.readInt() != ORIGIN_X || in.readInt() != ORIGIN_Y || in.readInt() != ORIGIN_Z) {
               throw new IOException("First Dungeon coordinate registration mismatch");
            }

            this.minX = in.readInt();
            this.minY = in.readInt();
            this.minZ = in.readInt();
            this.maxX = in.readInt();
            this.maxY = in.readInt();
            this.maxZ = in.readInt();
            this.palette = new BlockState[in.readUnsignedShort() + 1];
            if (this.palette.length < 2 || this.palette.length > 4096) {
               throw new IOException("Invalid First Dungeon palette");
            }

            boolean[] heightRelevant = new boolean[this.palette.length];

            for (int i = 1; i < this.palette.length; i++) {
               String id = in.readUTF();
               this.palette[i] = baked.resolve(id, null, Blocks.AIR.defaultBlockState());
               heightRelevant[i] = !this.palette[i].isAir();
               if (!heightRelevant[i] && !id.equals("minecraft:air")) {
                  throw new IOException("Unresolved dungeon state " + id);
               }
            }

            int count = in.readUnsignedShort();

            for (int ix = 0; ix < count; ix++) {
               int cx = in.readShort();
               int cz = in.readShort();
               int length = in.readInt();
               if (cx < this.minX >> 4 || cx > this.maxX >> 4 || cz < this.minZ >> 4 || cz > this.maxZ >> 4 || length < 11 || length > 524288) {
                  throw new IOException("Invalid First Dungeon chunk record");
               }

               byte[] raw = in.readNBytes(length);
               if (raw.length != length || this.chunks.put(ChunkPos.pack(cx, cz), new CloverCapitalArchitectureData.Chunk(raw, heightRelevant)) != null) {
                  throw new IOException("Truncated or duplicate First Dungeon chunk");
               }
            }

            if (in.read() != -1) {
               throw new IOException("Trailing First Dungeon data");
            }
         }
      } catch (IOException var12) {
         throw new UncheckedIOException(var12);
      }
   }

   CloverCapitalArchitectureData.Chunk chunk(int cx, int cz) {
      return cx >= this.minX >> 4 && cx <= this.maxX >> 4 && cz >= this.minZ >> 4 && cz <= this.maxZ >> 4 ? this.chunks.get(ChunkPos.pack(cx, cz)) : null;
   }

   public boolean affectsChunk(int cx, int cz) {
      return this.chunk(cx, cz) != null;
   }

   public BlockState stateAt(int x, int y, int z) {
      if (y >= this.minY && y <= this.maxY) {
         CloverCapitalArchitectureData.Chunk c = this.chunk(x >> 4, z >> 4);
         return c == null ? null : this.stateAt(c, x & 15 | (z & 15) << 4, y);
      } else {
         return null;
      }
   }

   BlockState stateAt(CloverCapitalArchitectureData.Chunk c, int col, int y) {
      return this.palette[c.stateAt(col, y)];
   }

   public void place(int cx, int cz, int min, int max, HageBaked.Sink out) {
      CloverCapitalArchitectureData.Chunk c = this.chunk(cx, cz);
      if (c != null) {
         for (int col = 0; col < 256; col++) {
            for (int j = c.columns[col]; j < c.columns[col + 1]; j++) {
               int run = c.spans[j];
               int low = Math.max(min, run & 1023);
               int high = Math.min(max, run >>> 10 & 1023);
               BlockState state = this.palette[run >>> 20];

               for (int y = low; y <= high; y++) {
                  out.set(col & 15, y, col >>> 4, state);
               }
            }
         }
      }
   }

   static {
      String file = "/data/blockclover/first_dungeon/anchors.json";

      try {
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(CloverFirstDungeon.class.getResourceAsStream(file), file), StandardCharsets.UTF_8
            )) {
            JsonObject anchors = JsonParser.parseReader(in).getAsJsonObject();
            BlockPos origin = position(anchors, "origin");
            ORIGIN_X = origin.getX();
            ORIGIN_Y = origin.getY();
            ORIGIN_Z = origin.getZ();
            ENTRANCE = position(anchors, "entrance");
            GATE_OUTSIDE = position(anchors, "outer");
            GATE_INSIDE = position(anchors, "inner");
            SCROLL = position(anchors, "scroll");
            GATE_MIN = position(anchors, "min");
            GATE_MAX = position(anchors, "max");
         }
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }
}
