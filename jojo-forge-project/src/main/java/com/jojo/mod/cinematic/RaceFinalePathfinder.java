package com.jojo.mod.cinematic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Pathfinder A* ligero sobre chunks cargados del Level para calcular la ruta optima
 * libre de agua, lava, techos/hojas, paredes y grietas hasta la meta de la carrera.
 */
public final class RaceFinalePathfinder {
   public record PathResult(
      RaceFinaleSpline spline,
      int rawNodeCount,
      int expandedNodes,
      long computeMillis,
      boolean reachedGoal,
      boolean usedFallback
   ) {
   }

   private static final int MAX_EXPANDED = 14000;
   private static final long TIME_BUDGET_MS = 120L;
   private static final double CORRIDOR_HALF_WIDTH = 52.0;

   private static final int[][] DIRS_8 = {
      { 1,  0}, {-1,  0}, { 0,  1}, { 0, -1},
      { 1,  1}, { 1, -1}, {-1,  1}, {-1, -1}
   };

   private static final class Node {
      final int x;
      final int y;
      final int z;
      final long key;
      double g;
      double f;
      Node parent;

      Node(int x, int y, int z, long key, double g, double f, Node parent) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.key = key;
         this.g = g;
         this.f = f;
         this.parent = parent;
      }
   }

   private RaceFinalePathfinder() {
   }

   public static PathResult findOptimalRoute(Level level, Vec3 rawStart, Vec3 rawGoal) {
      long startNs = System.nanoTime();
      Vec3 flatDir = new Vec3(rawGoal.x - rawStart.x, 0.0, rawGoal.z - rawStart.z);
      Vec3 dir = flatDir.lengthSqr() > 1.0E-5 ? flatDir.normalize() : new Vec3(0.0, 0.0, 1.0);
      Vec3 right = new Vec3(-dir.z, 0.0, dir.x);

      Vec3 safeGoalVec = clampGoalToLoadedChunks(level, rawStart, rawGoal);
      BlockPos startPos = snapNearestWalkable(level, rawStart, 10);
      BlockPos goalPos = snapNearestWalkable(level, safeGoalVec, 12);

      if (startPos == null || goalPos == null || startPos.distSqr(goalPos) < 9.0) {
         List<Vec3> fb = buildSafeFallbackPoints(level, rawStart, safeGoalVec);
         long ms = (System.nanoTime() - startNs) / 1_000_000L;
         return new PathResult(new RaceFinaleSpline(fb), fb.size(), 0, ms, false, true);
      }

      PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));
      Map<Long, Node> bestKnown = new HashMap<>(4096);
      Set<Long> closed = new HashSet<>(4096);
      Map<Long, Double> penaltyCache = new HashMap<>(4096);

      long startKey = BlockPos.asLong(startPos.getX(), startPos.getY(), startPos.getZ());
      double h0 = heuristic(startPos.getX(), startPos.getY(), startPos.getZ(), goalPos);
      Node startNode = new Node(startPos.getX(), startPos.getY(), startPos.getZ(), startKey, 0.0, h0, null);
      open.add(startNode);
      bestKnown.put(startKey, startNode);

      Node bestClosest = startNode;
      double bestGoalDistSq = startPos.distSqr(goalPos);
      boolean reached = false;
      int expanded = 0;

      while (!open.isEmpty() && expanded < MAX_EXPANDED) {
         if ((expanded & 255) == 0 && (System.nanoTime() - startNs) > TIME_BUDGET_MS * 1_000_000L) {
            break;
         }

         Node cur = open.poll();
         if (!closed.add(cur.key)) {
            continue;
         }
         expanded++;

         double curDistSq = distSq3(cur.x, cur.y, cur.z, goalPos);
         if (curDistSq < bestGoalDistSq) {
            bestGoalDistSq = curDistSq;
            bestClosest = cur;
         }
         if (curDistSq <= 6.25) {
            bestClosest = cur;
            reached = true;
            break;
         }

         for (int[] d : DIRS_8) {
            int dx = d[0];
            int dz = d[1];
            int nx = cur.x + dx;
            int nz = cur.z + dz;
            if (!RaceFinaleTerrainSampler.isLoaded(level, nx, nz)) {
               continue;
            }

            // Mantener busqueda en un corredor ancho respecto a start -> goal
            double relX = (nx + 0.5) - rawStart.x;
            double relZ = (nz + 0.5) - rawStart.z;
            double lateral = Math.abs(relX * right.x + relZ * right.z);
            if (lateral > CORRIDOR_HALF_WIDTH) {
               continue;
            }

            // Si el paso es diagonal, verificar que no cruce por una esquina bloqueada
            if (dx != 0 && dz != 0) {
               if (!isCornerColumnClear(level, cur.x + dx, cur.y, cur.z)
                  || !isCornerColumnClear(level, cur.x, cur.y, cur.z + dz)) {
                  continue;
               }
            }

            // Diferencia maxima de altura entre nodos vecinos: +-1 bloque
            int ny = findStepY(level, nx, cur.y, nz);
            if (ny == Integer.MIN_VALUE) {
               continue;
            }

            long nKey = BlockPos.asLong(nx, ny, nz);
            if (closed.contains(nKey)) {
               continue;
            }

            double moveCost = (dx != 0 && dz != 0) ? 1.41421356 : 1.0;
            double stepYCost = (ny != cur.y) ? 0.35 : 0.0;
            double openPenalty = getCachedOpenPenalty(level, penaltyCache, nx, ny, nz, nKey);
            double tentativeG = cur.g + moveCost + stepYCost + openPenalty;

            Node prev = bestKnown.get(nKey);
            if (prev != null && tentativeG >= prev.g) {
               continue;
            }

            double f = tentativeG + heuristic(nx, ny, nz, goalPos);
            Node next = new Node(nx, ny, nz, nKey, tentativeG, f, cur);
            bestKnown.put(nKey, next);
            open.add(next);
         }
      }

      List<BlockPos> chain = new ArrayList<>();
      for (Node n = bestClosest; n != null; n = n.parent) {
         chain.add(new BlockPos(n.x, n.y, n.z));
      }
      Collections.reverse(chain);

      if (chain.size() < 3) {
         List<Vec3> fb = buildSafeFallbackPoints(level, rawStart, safeGoalVec);
         long ms = (System.nanoTime() - startNs) / 1_000_000L;
         return new PathResult(new RaceFinaleSpline(fb), fb.size(), expanded, ms, false, true);
      }

      List<Vec3> rawCenters = new ArrayList<>(chain.size());
      for (BlockPos bp : chain) {
         double exactY = RaceFinaleTerrainSampler.snapGroundY(level, bp.getX() + 0.5, bp.getZ() + 0.5, bp.getY(), 2);
         rawCenters.add(new Vec3(bp.getX() + 0.5, exactY, bp.getZ() + 0.5));
      }

      List<Vec3> simplified = RaceFinaleSpline.simplifyWaypoints(level, rawCenters);
      RaceFinaleSpline spline = new RaceFinaleSpline(simplified);
      long ms = (System.nanoTime() - startNs) / 1_000_000L;
      return new PathResult(spline, chain.size(), expanded, ms, reached, false);
   }

   private static Vec3 clampGoalToLoadedChunks(Level level, Vec3 start, Vec3 rawGoal) {
      double dist = Math.hypot(rawGoal.x - start.x, rawGoal.z - start.z);
      if (dist < 1.0) {
         return start.add(0.0, 0.0, 32.0);
      }
      double dirX = (rawGoal.x - start.x) / dist;
      double dirZ = (rawGoal.z - start.z) / dist;

      // Avanza desde start hasta el borde maximo de chunks cargados con margen de seguridad (10 bloques)
      double lastSafe = 12.0;
      for (double s = 12.0; s <= dist; s += 4.0) {
         int tx = Mth.floor(start.x + dirX * s);
         int tz = Mth.floor(start.z + dirZ * s);
         int marginX = Mth.floor(start.x + dirX * (s + 10.0));
         int marginZ = Mth.floor(start.z + dirZ * (s + 10.0));
         if (RaceFinaleTerrainSampler.isLoaded(level, tx, tz)
            && RaceFinaleTerrainSampler.isLoaded(level, marginX, marginZ)) {
            lastSafe = s;
         } else {
            break;
         }
      }
      return new Vec3(start.x + dirX * lastSafe, rawGoal.y, start.z + dirZ * lastSafe);
   }

   private static BlockPos snapNearestWalkable(Level level, Vec3 target, int maxRadius) {
      int cx = Mth.floor(target.x);
      int cz = Mth.floor(target.z);
      int cy = Mth.floor(target.y);
      BlockPos best = null;
      double bestScore = Double.MAX_VALUE;

      for (int r = 0; r <= maxRadius; r++) {
         for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
               if (Math.abs(dx) != r && Math.abs(dz) != r) {
                  continue;
               }
               int x = cx + dx;
               int z = cz + dz;
               if (!RaceFinaleTerrainSampler.isLoaded(level, x, z)) {
                  continue;
               }
               double snapped = RaceFinaleTerrainSampler.trySnapGroundY(level, x + 0.5, z + 0.5, cy, 12);
               if (Double.isNaN(snapped)) {
                  continue;
               }
               int ny = RaceFinaleTerrainSampler.surfaceToAirNodeY(snapped);
               if (!RaceFinaleTerrainSampler.isNodeWalkable(level, x, ny, z)
                  || RaceFinaleTerrainSampler.hasCliffDrop(level, x, ny, z)) {
                  continue;
               }
               double score = dx * dx + dz * dz + Math.abs(ny - cy) * 2.5;
               if (score < bestScore) {
                  bestScore = score;
                  best = new BlockPos(x, ny, z);
               }
            }
         }
         if (best != null) {
            return best;
         }
      }
      return null;
   }

   private static int findStepY(Level level, int nx, int curY, int nz) {
      int[] offsets = {0, 1, -1};
      for (int dy : offsets) {
         int ny = curY + dy;
         if (RaceFinaleTerrainSampler.isNodeWalkable(level, nx, ny, nz)
            && !RaceFinaleTerrainSampler.hasCliffDrop(level, nx, ny, nz)) {
            return ny;
         }
      }
      return Integer.MIN_VALUE;
   }

   private static boolean isCornerColumnClear(Level level, int x, int y, int z) {
      return RaceFinaleTerrainSampler.isNodeWalkable(level, x, y, z)
         || RaceFinaleTerrainSampler.isNodeWalkable(level, x, y + 1, z)
         || RaceFinaleTerrainSampler.isNodeWalkable(level, x, y - 1, z);
   }

   /**
    * Penaliza nodos a <= 2 bloques de paredes, arboles/hojas, agua/lava o precipicios
    * para preferir caminos anchos, abiertos y seguros.
    */
   private static double getCachedOpenPenalty(
      Level level, Map<Long, Double> cache, int x, int y, int z, long key
   ) {
      Double cached = cache.get(key);
      if (cached != null) {
         return cached;
      }
      double penalty = 0.0;
      BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

      for (int radius = 1; radius <= 2; radius++) {
         double wFluid = (radius == 1) ? 5.5 : 2.2;
         double wCliff = (radius == 1) ? 6.0 : 2.2;
         double wWall = (radius == 1) ? 4.0 : 1.5;

         for (int[] d : DIRS_8) {
            int ox = x + d[0] * radius;
            int oz = z + d[1] * radius;
            if (!RaceFinaleTerrainSampler.isLoaded(level, ox, oz)) {
               penalty += wWall;
               continue;
            }
            if (RaceFinaleTerrainSampler.isHazardousFluid(level, mpos.set(ox, y - 1, oz))
               || RaceFinaleTerrainSampler.isHazardousFluid(level, mpos.set(ox, y, oz))) {
               penalty += wFluid;
               continue;
            }
            if (RaceFinaleTerrainSampler.hasCliffDrop(level, ox, y, oz)) {
               penalty += wCliff;
            }
            boolean blocked = false;
            for (int dy = 0; dy <= 2; dy++) {
               if (!RaceFinaleTerrainSampler.isAirOrPassableForHorse(level, mpos.set(ox, y + dy, oz))) {
                  blocked = true;
                  break;
               }
            }
            if (blocked) {
               penalty += wWall;
            }
         }
      }

      cache.put(key, penalty);
      return penalty;
   }

   private static double heuristic(int x, int y, int z, BlockPos goal) {
      double dx = goal.getX() - x;
      double dy = goal.getY() - y;
      double dz = goal.getZ() - z;
      return 1.15 * Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   private static double distSq3(int x, int y, int z, BlockPos b) {
      double dx = b.getX() - x;
      double dy = b.getY() - y;
      double dz = b.getZ() - z;
      return dx * dx + dy * dy + dz * dz;
   }

   private static List<Vec3> buildSafeFallbackPoints(Level level, Vec3 start, Vec3 goal) {
      List<Vec3> pts = new ArrayList<>();
      double refY = RaceFinaleTerrainSampler.snapGroundY(level, start.x, start.z, start.y, 10);
      pts.add(new Vec3(start.x, refY, start.z));
      for (int i = 1; i <= 6; i++) {
         double u = (double)i / 6.0;
         Vec3 p = start.lerp(goal, u);
         refY = RaceFinaleTerrainSampler.snapGroundY(level, p.x, p.z, refY, 6);
         pts.add(new Vec3(p.x, refY, p.z));
      }
      return pts;
   }
}
