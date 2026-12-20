package com.jojo.mod.cinematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Utilidades compartidas (server + client) para evaluar transitabilidad A*,
 * detectar agua/lava/grietas, realizar ground snapping exacto por VoxelShape
 * y ajustar carriles laterales dinamicamente sin atravesar paredes ni obstaculos.
 */
public final class RaceFinaleTerrainSampler {
   private RaceFinaleTerrainSampler() {
   }

   public static boolean isLoaded(Level level, int blockX, int blockZ) {
      return level != null && level.hasChunk(blockX >> 4, blockZ >> 4);
   }

   public static boolean isWaterBlock(Level level, BlockPos pos) {
      return level != null && isLoaded(level, pos.getX(), pos.getZ()) && level.getFluidState(pos).is(FluidTags.WATER);
   }

   public static boolean isHazardousFluid(Level level, BlockPos pos) {
      if (level == null || !isLoaded(level, pos.getX(), pos.getZ())) {
         return false;
      }
      FluidState fs = level.getFluidState(pos);
      return !fs.isEmpty() && !fs.is(FluidTags.WATER);
   }

   public static double getWalkableSurfaceTopY(Level level, BlockPos pos) {
      FluidState fs = level.getFluidState(pos);
      if (fs.is(FluidTags.WATER)) {
         return (double)pos.getY() + Mth.clamp((double)fs.getHeight(level, pos), 0.15, 0.95);
      }
      return (double)pos.getY() + level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y);
   }

   public static int surfaceToAirNodeY(double surfaceY) {
      return Mth.ceil(surfaceY - 0.01);
   }

   public static boolean isWalkableGroundBlock(Level level, BlockPos pos) {
      if (level == null || !isLoaded(level, pos.getX(), pos.getZ())) {
         return false;
      }
      FluidState fs = level.getFluidState(pos);
      if (!fs.isEmpty()) {
         if (fs.is(FluidTags.WATER)) {
            return level.getFluidState(pos.above()).isEmpty();
         }
         return false;
      }
      BlockState st = level.getBlockState(pos);
      if (st.is(BlockTags.LEAVES)
         || st.is(BlockTags.FENCES)
         || st.is(BlockTags.WALLS)
         || st.is(BlockTags.CAMPFIRES)
         || st.is(Blocks.CACTUS)
         || st.is(Blocks.MAGMA_BLOCK)
         || st.is(Blocks.SWEET_BERRY_BUSH)) {
         return false;
      }
      VoxelShape shape = st.getCollisionShape(level, pos);
      return !shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.05;
   }

   public static boolean isAirOrPassableForHorse(Level level, BlockPos pos) {
      if (level == null || !isLoaded(level, pos.getX(), pos.getZ())) {
         return false;
      }
      if (!level.getFluidState(pos).isEmpty()) {
         return false;
      }
      BlockState st = level.getBlockState(pos);
      if (st.is(BlockTags.LEAVES)
         || st.is(Blocks.COBWEB)
         || st.is(Blocks.CACTUS)
         || st.is(Blocks.SWEET_BERRY_BUSH)) {
         return false;
      }
      return st.getCollisionShape(level, pos).isEmpty();
   }

   /**
    * Verifica que un nodo (x, y, z) tenga suelo solido debajo, cero fluidos
    * y al menos 3 bloques libres arriba para caballo + jinete.
    */
   public static boolean isNodeWalkable(Level level, int x, int y, int z) {
      if (level == null || !isLoaded(level, x, z)) {
         return false;
      }
      if (y <= level.getMinBuildHeight() + 3 || y >= level.getMaxBuildHeight() - 4) {
         return false;
      }
      BlockPos groundPos = new BlockPos(x, y - 1, z);
      if (!isWalkableGroundBlock(level, groundPos)) {
         return false;
      }
      BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
      for (int dy = 0; dy <= 2; dy++) {
         mpos.set(x, y + dy, z);
         if (!isAirOrPassableForHorse(level, mpos)) {
            return false;
         }
      }
      return true;
   }

   /**
    * Detecta si debajo de (x, y, z) hay una caida superior a 2 bloques (grieta o precipicio)
    * o presencia de agua/lava en el pozo.
    */
   public static boolean hasCliffDrop(Level level, int x, int y, int z) {
      if (level == null || !isLoaded(level, x, z)) {
         return true;
      }
      BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
      for (int drop = 1; drop <= 3; drop++) {
         mpos.set(x, y - drop, z);
         if (isHazardousFluid(level, mpos)) {
            return true;
         }
         if (isWalkableGroundBlock(level, mpos)) {
            return false;
         }
      }
      return true;
   }

   /**
    * Ground snapping exacto usando VoxelShape: escanea +-verticalRange bloques respecto a prevY,
    * elige la superficie transitable con 3 bloques libres encima mas cercana a prevY.
    */
   public static double snapGroundY(Level level, double x, double z, double prevY, int verticalRange) {
      if (level == null) {
         return prevY;
      }
      int bx = Mth.floor(x);
      int bz = Mth.floor(z);
      if (!isLoaded(level, bx, bz)) {
         return prevY;
      }
      int refBlockY = Mth.floor(prevY);
      int minY = Math.max(level.getMinBuildHeight() + 1, refBlockY - verticalRange - 1);
      int maxY = Math.min(level.getMaxBuildHeight() - 4, refBlockY + verticalRange);

      double bestY = Double.NaN;
      double bestDiff = Double.MAX_VALUE;
      BlockPos.MutableBlockPos groundPos = new BlockPos.MutableBlockPos();
      BlockPos.MutableBlockPos clearPos = new BlockPos.MutableBlockPos();

      for (int y = maxY; y >= minY; y--) {
         groundPos.set(bx, y, bz);
         if (!isWalkableGroundBlock(level, groundPos)) {
            continue;
         }
         double topY = getWalkableSurfaceTopY(level, groundPos);
         double diff = Math.abs(topY - prevY);
         if (diff > (double)verticalRange + 0.45) {
            continue;
         }

         int clearStart = isWaterBlock(level, groundPos) ? (y + 1) : surfaceToAirNodeY(topY);
         boolean clear = true;
         for (int dy = 0; dy <= 2; dy++) {
            clearPos.set(bx, clearStart + dy, bz);
            if (!isAirOrPassableForHorse(level, clearPos)) {
               clear = false;
               break;
            }
         }
         if (!clear) {
            continue;
         }

         if (diff < bestDiff) {
            bestDiff = diff;
            bestY = topY;
         }
      }
      return Double.isNaN(bestY) ? prevY : bestY;
   }

   /** Exact ground Y check that returns Double.NaN if no walkable ground exists within range. */
   public static double trySnapGroundY(Level level, double x, double z, double prevY, int verticalRange) {
      if (level == null) {
         return Double.NaN;
      }
      int bx = Mth.floor(x);
      int bz = Mth.floor(z);
      if (!isLoaded(level, bx, bz)) {
         return Double.NaN;
      }
      int refBlockY = Mth.floor(prevY);
      int minY = Math.max(level.getMinBuildHeight() + 1, refBlockY - verticalRange - 1);
      int maxY = Math.min(level.getMaxBuildHeight() - 4, refBlockY + verticalRange);

      double bestY = Double.NaN;
      double bestDiff = Double.MAX_VALUE;
      BlockPos.MutableBlockPos groundPos = new BlockPos.MutableBlockPos();
      BlockPos.MutableBlockPos clearPos = new BlockPos.MutableBlockPos();

      for (int y = maxY; y >= minY; y--) {
         groundPos.set(bx, y, bz);
         if (!isWalkableGroundBlock(level, groundPos)) {
            continue;
         }
         double topY = getWalkableSurfaceTopY(level, groundPos);
         double diff = Math.abs(topY - prevY);
         if (diff > (double)verticalRange + 0.45) {
            continue;
         }

         int clearStart = isWaterBlock(level, groundPos) ? (y + 1) : surfaceToAirNodeY(topY);
         boolean clear = true;
         for (int dy = 0; dy <= 2; dy++) {
            clearPos.set(bx, clearStart + dy, bz);
            if (!isAirOrPassableForHorse(level, clearPos)) {
               clear = false;
               break;
            }
         }
         if (clear && diff < bestDiff) {
            bestDiff = diff;
            bestY = topY;
         }
      }
      return bestY;
   }

   /**
    * Verifica que una columna de caballo (con ligero radio de seguridad) sea transitable:
    * sin bloques solidos, sin agua/lava, sin hojas ni grietas > 2 bloques.
    */
   public static boolean isHorseColumnSafe(Level level, double x, double z, double refY) {
      double snapped = trySnapGroundY(level, x, z, refY, 2);
      if (Double.isNaN(snapped)) {
         return false;
      }
      int bx = Mth.floor(x);
      int bz = Mth.floor(z);
      int ny = surfaceToAirNodeY(snapped);
      if (hasCliffDrop(level, bx, ny, bz)) {
         return false;
      }
      // Revisa bordes del ancho del caballo (+-0.38) para no rozar paredes ni caer por bordes
      double r = 0.38;
      double[][] corners = {{x + r, z}, {x - r, z}, {x, z + r}, {x, z - r}};
      for (double[] c : corners) {
         int cx = Mth.floor(c[0]);
         int cz = Mth.floor(c[1]);
         if (cx == bx && cz == bz) {
            continue;
         }
         if (!isLoaded(level, cx, cz)) {
            return false;
         }
         if (!isNodeWalkable(level, cx, ny, cz)
            && !isNodeWalkable(level, cx, ny + 1, cz)
            && !isNodeWalkable(level, cx, ny - 1, cz)) {
            return false;
         }
      }
      return true;
   }

   /**
    * Ajusta dinamicamente el carril lateral desde la linea central segura hacia desiredOffset.
    * Si encuentra un muro, arbol, agua o grieta, reduce el desplazamiento acercando el caballo al centro.
    */
   public static double resolveSafeLateralOffset(
      Level level, Vec3 centerPos, Vec3 rightDir, double refY, double desiredOffset
   ) {
      if (level == null || rightDir == null || Math.abs(desiredOffset) < 0.08) {
         return 0.0;
      }
      int steps = 8;
      double safeOffset = 0.0;
      for (int i = 1; i <= steps; i++) {
         double testOffset = desiredOffset * ((double)i / (double)steps);
         double tx = centerPos.x + rightDir.x * testOffset;
         double tz = centerPos.z + rightDir.z * testOffset;
         if (!isHorseColumnSafe(level, tx, tz, refY)) {
            break;
         }
         safeOffset = testOffset;
      }
      return safeOffset;
   }
}
