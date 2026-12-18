package com.blockclover.worldgen;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class CloverCapitalArchitecture {
   private final CloverCapitalArchitectureData data = CloverCapitalArchitectureData.load();
   private final BlockState[] states;
   private final CloverCapitalArchitecture.Bounds bounds;

   public CloverCapitalArchitecture(HageBaked baked) {
      int[] b = this.data.bounds;
      this.bounds = new CloverCapitalArchitecture.Bounds(b[0], b[1], b[2], b[3], b[4], b[5]);
      this.states = new BlockState[this.data.palette.length];

      for (int i = 1; i < this.states.length; i++) {
         this.states[i] = baked.resolve(this.data.palette[i], null, Blocks.AIR.defaultBlockState());
         if (this.states[i].isAir()) {
            throw new IllegalStateException("Missing Royal Capital block state " + this.data.palette[i]);
         }
      }
   }

   public CloverCapitalArchitecture.Bounds bounds() {
      return this.bounds;
   }

   public boolean affectsChunk(int cx, int cz) {
      return this.data.contains(cx, cz);
   }

   public BlockState stateAt(int x, int y, int z) {
      CloverCapitalArchitectureData.Chunk c = this.data.chunk(x >> 4, z >> 4);
      return c == null ? null : this.states[c.stateAt(x & 15 | (z & 15) << 4, y)];
   }

   public int topAt(int x, int z) {
      CloverCapitalArchitectureData.Chunk c = this.data.chunk(x >> 4, z >> 4);
      return c == null ? Integer.MIN_VALUE : c.topAt(x & 15 | (z & 15) << 4);
   }

   public void place(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      CloverCapitalArchitectureData.Chunk c = this.data.chunk(cx, cz);
      if (c != null) {
         for (int col = 0; col < 256; col++) {
            int x = col & 15;
            int z = col >>> 4;

            for (int j = c.columns[col]; j < c.columns[col + 1]; j++) {
               int span = c.spans[j];
               int low = Math.max(minY, span & 1023);
               int high = Math.min(maxY, span >>> 10 & 1023);
               BlockState state = this.states[span >>> 20];

               for (int y = low; y <= high; y++) {
                  out.set(x, y, z, state);
               }
            }
         }
      }
   }

   public record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
   }
}
