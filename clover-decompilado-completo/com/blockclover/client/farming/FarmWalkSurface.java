package com.blockclover.client.farming;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.zip.GZIPInputStream;
import net.minecraft.world.phys.Vec3;

final class FarmWalkSurface {
   private static final int[] DX = new int[]{1, 0, -1, 0};
   private static final int[] DZ = new int[]{0, 1, 0, -1};
   private final int x0;
   private final int z0;
   private final int width;
   private final int depth;
   private final int gate;
   private final int churchX;
   private final int churchZ;
   private final int churchEast;
   private final int churchSouth;
   private final byte[] steps;
   private final short[] heights;

   FarmWalkSurface(JsonObject manifest) throws IOException {
      JsonObject grid = manifest.getAsJsonObject("grid");
      this.x0 = grid.get("x0").getAsInt();
      this.z0 = grid.get("z0").getAsInt();
      this.width = grid.get("w").getAsInt();
      this.depth = grid.get("d").getAsInt();
      JsonArray church = manifest.getAsJsonArray("church");
      this.churchX = church.get(0).getAsInt();
      this.churchZ = church.get(1).getAsInt();
      this.churchEast = this.churchX + church.get(2).getAsInt();
      this.churchSouth = this.churchZ + church.get(3).getAsInt();
      JsonArray entry = manifest.getAsJsonArray("gate");
      this.gate = this.index(entry.get(0).getAsInt(), entry.get(1).getAsInt());
      this.steps = new byte[this.width * this.depth];
      this.heights = new short[this.steps.length];

      try (DataInputStream stream = new DataInputStream(
            new GZIPInputStream(Objects.requireNonNull(FarmWalkSurface.class.getResourceAsStream("/assets/blockclover/farming/stove_routes.bin.gz")))
         )) {
         for (int i = 0; i < this.steps.length; i++) {
            this.heights[i] = stream.readShort();
            this.steps[i] = stream.readByte();
         }

         if (stream.read() != -1) {
            throw new IOException("Unexpected Hage navigation surface size");
         }
      }
   }

   private int index(int x, int z) {
      return x >= this.x0 && z >= this.z0 && x < this.x0 + this.width && z < this.z0 + this.depth ? (z - this.z0) * this.width + x - this.x0 : -1;
   }

   List<Vec3> between(Vec3 from, Vec3 to) {
      int start = this.index((int)Math.floor(from.x), (int)Math.floor(from.z));
      int end = this.index((int)Math.floor(to.x), (int)Math.floor(to.z));
      return start >= 0 && end >= 0 && this.heights[start] != -32768 ? this.path(start, end) : List.of();
   }

   List<Vec3> route(Vec3 feet, Vec3 stove) {
      int x = (int)Math.floor(feet.x);
      int z = (int)Math.floor(feet.z);
      int start = this.index(x, z);
      int end = this.index((int)Math.floor(stove.x), (int)Math.floor(stove.z));
      if (start < 0 || end < 0 || this.heights[start] == -32768) {
         return List.of();
      } else if (x >= this.churchX && x < this.churchEast && z >= this.churchZ && z < this.churchSouth) {
         return this.path(start, end);
      } else {
         List<Vec3> lane = this.path(start, this.gate);
         if (lane.isEmpty()) {
            return lane;
         } else {
            List<Vec3> yard = this.path(this.gate, end);
            if (yard.isEmpty()) {
               return yard;
            } else {
               lane.addAll(yard.subList(1, yard.size()));
               return lane;
            }
         }
      }
   }

   private List<Vec3> path(int start, int goal) {
      int gx = goal % this.width;
      int gz = goal / this.width;
      PriorityQueue<FarmWalkSurface.Node> queue = new PriorityQueue<>(Comparator.comparingDouble(FarmWalkSurface.Node::score));
      int[] best = new int[this.steps.length];
      Arrays.fill(best, Integer.MAX_VALUE);
      best[start] = 0;
      queue.add(new FarmWalkSurface.Node(start, 0, 0.0, null));

      for (int tried = 0; !queue.isEmpty() && tried < 24000; tried++) {
         FarmWalkSurface.Node node = queue.remove();
         int cell = node.cell;
         if (cell == goal) {
            List<Vec3> lane = new ArrayList<>();

            for (FarmWalkSurface.Node n = node; n != null; n = n.previous) {
               lane.add(new Vec3(this.x0 + n.cell % this.width + 0.5, this.heights[n.cell] / 16.0 + 0.1, this.z0 + n.cell / this.width + 0.5));
            }

            Collections.reverse(lane);
            return lane;
         }

         if (node.distance == best[cell]) {
            for (int d = 0; d < 4; d++) {
               if ((this.steps[cell] & 1 << d) != 0) {
                  int nx = cell % this.width + DX[d];
                  int nz = cell / this.width + DZ[d];
                  int next = nz * this.width + nx;
                  int travel = node.distance + 1;
                  if (travel < best[next]) {
                     best[next] = travel;
                     queue.add(new FarmWalkSurface.Node(next, travel, travel + 1.05 * (Math.abs(nx - gx) + Math.abs(nz - gz)), node));
                  }
               }
            }
         }
      }

      return List.of();
   }

   private record Node(int cell, int distance, double score, FarmWalkSurface.Node previous) {
   }
}
