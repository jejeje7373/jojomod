package com.blockclover.client.magic.vfx;

import com.blockclover.aim.SpellClip;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

final class CloverVfxGround {
   static final int SCAN = 7;
   private static final int CACHE = 256;
   private static final long EMPTY = Long.MIN_VALUE;
   private final long[] keys = new long[256];
   private final double[] values = new double[256];
   private final MutableBlockPos pos = new MutableBlockPos();
   private final boolean waterSurface;
   private final boolean sampleShape;
   @Nullable
   private Level level;

   CloverVfxGround() {
      this(false);
   }

   CloverVfxGround(boolean waterSurface) {
      this(waterSurface, false);
   }

   CloverVfxGround(boolean waterSurface, boolean sampleShape) {
      this.waterSurface = waterSurface;
      this.sampleShape = sampleShape;
   }

   void beginFrame(Level level) {
      this.level = level;
      Arrays.fill(this.keys, Long.MIN_VALUE);
   }

   void release() {
      this.level = null;
   }

   double at(double x, double z, double hintY) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int top = (int)Math.floor(hintY) + (this.sampleShape ? 0 : 2);
      long key = this.waterSurface
         ? BlockPos.asLong((int)Math.floor(x * 8.0), (int)Math.floor(hintY * 8.0), (int)Math.floor(z * 8.0))
         : (
            this.sampleShape
               ? BlockPos.asLong((int)Math.floor(x * 16.0), top, (int)Math.floor(z * 16.0))
               : (long)bx << 38 ^ (long)(bz & 67108863) << 12 ^ top & 4095
         );
      int slot = (int)(key ^ key >>> 29) & 0xFF;

      for (int probe = 0; probe < 8; probe++) {
         int s = slot + probe & 0xFF;
         if (this.keys[s] == key) {
            return this.values[s];
         }

         if (this.keys[s] == Long.MIN_VALUE) {
            double v = this.waterSurface ? this.water(x, z, hintY) : this.scan(x, z, bx, bz, top);
            this.keys[s] = key;
            this.values[s] = v;
            return v;
         }
      }

      return this.waterSurface ? this.water(x, z, hintY) : this.scan(x, z, bx, bz, top);
   }

   private double water(double x, double z, double y) {
      if (this.level != null && this.level.hasChunk((int)Math.floor(x) >> 4, (int)Math.floor(z) >> 4)) {
         Vec3 top = new Vec3(x, y + 0.05, z);
         Vec3 bottom = new Vec3(x, y - 24.0, z);
         BlockHitResult floor = SpellClip.ground(this.level, top, bottom);
         return floor.getType() == Type.BLOCK ? floor.getLocation().y : Double.NaN;
      } else {
         return Double.NaN;
      }
   }

   private double scan(double x, double z, int bx, int bz, int top) {
      if (this.level != null && this.level.hasChunk(bx >> 4, bz >> 4)) {
         for (int y = top; y > top - 7; y--) {
            BlockState state = this.level.getBlockState(this.pos.set(bx, y, bz));
            if (!state.isAir()) {
               VoxelShape shape = state.getCollisionShape(this.level, this.pos);
               if (!shape.isEmpty()) {
                  double height = this.sampleShape ? shape.max(Axis.Y, z - bz, x - bx) : shape.max(Axis.Y);
                  if (Double.isFinite(height)) {
                     return y + height;
                  }
               }
            }
         }

         return Double.NaN;
      } else {
         return Double.NaN;
      }
   }
}
