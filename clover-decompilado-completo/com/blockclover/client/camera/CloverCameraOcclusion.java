package com.blockclover.client.camera;

import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CloverCameraOcclusion {
   static final double NEAR_BOX = 0.16;
   private static final ThreadLocal<MutableBlockPos> POS = ThreadLocal.withInitial(MutableBlockPos::new);
   private static final ThreadLocal<boolean[]> HIT = ThreadLocal.withInitial(() -> new boolean[1]);

   private CloverCameraOcclusion() {
   }

   static boolean free(Level level, Vec3 point) {
      return free(level, point, 0.16);
   }

   static boolean free(Level level, Vec3 point, double half) {
      double minX = point.x - half;
      double minY = point.y - half;
      double minZ = point.z - half;
      double maxX = point.x + half;
      double maxY = point.y + half;
      double maxZ = point.z + half;
      int x0 = Mth.floor(minX);
      int x1 = Mth.floor(maxX);
      int y0 = Mth.floor(minY);
      int y1 = Mth.floor(maxY);
      int z0 = Mth.floor(minZ);
      int z1 = Mth.floor(maxZ);
      MutableBlockPos pos = POS.get();
      boolean[] found = HIT.get();

      for (int x = x0; x <= x1; x++) {
         for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
               pos.set(x, y, z);
               BlockState state = level.getBlockState(pos);
               if (!state.isAir()) {
                  VoxelShape shape = state.getVisualShape(level, pos, CollisionContext.empty());
                  if (!shape.isEmpty()) {
                     if (shape == Shapes.block()) {
                        if (x < maxX && x + 1.0 > minX && y < maxY && y + 1.0 > minY && z < maxZ && z + 1.0 > minZ) {
                           return false;
                        }
                     } else if (!(x + shape.min(Axis.X) >= maxX)
                        && !(x + shape.max(Axis.X) <= minX)
                        && !(y + shape.min(Axis.Y) >= maxY)
                        && !(y + shape.max(Axis.Y) <= minY)
                        && !(z + shape.min(Axis.Z) >= maxZ)
                        && !(z + shape.max(Axis.Z) <= minZ)) {
                        int bx = x;
                        int by = y;
                        int bz = z;
                        found[0] = false;
                        shape.forAllBoxes((sx0, sy0, sz0, sx1, sy1, sz1) -> {
                           if (!found[0] && bx + sx0 < maxX && bx + sx1 > minX && by + sy0 < maxY && by + sy1 > minY && bz + sz0 < maxZ && bz + sz1 > minZ) {
                              found[0] = true;
                           }
                        });
                        if (found[0]) {
                           return false;
                        }
                     }
                  }
               }
            }
         }
      }

      return true;
   }

   static double firstHit(Level level, Entity entity, Vec3 from, Vec3 to) {
      BlockHitResult hit = level.clip(new ClipContext(from, to, Block.VISUAL, Fluid.NONE, entity));
      return hit.getType() == Type.MISS ? -1.0 : hit.getLocation().distanceTo(from);
   }
}
