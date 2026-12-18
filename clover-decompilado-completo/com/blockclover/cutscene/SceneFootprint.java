package com.blockclover.cutscene;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class SceneFootprint {
   private SceneFootprint() {
   }

   public static boolean contains(int dx, int dz, int radius) {
      if (dx < -radius - 3) {
         return dx >= -radius - 13 && dz >= -radius && dz <= 3;
      } else if (dx > radius) {
         return false;
      } else if (dx < -radius) {
         return Math.abs(dz) <= Math.min(radius, 6);
      } else {
         return dx >= 0 && dz >= 0 ? dz <= radius + 4 : Math.abs(dz) <= radius && Math.abs(dx) + Math.abs(dz) <= 2 * radius - Math.min(radius / 2, 4);
      }
   }

   public static boolean interior(int dx, int dz, int radius) {
      return contains(dx - 1, dz - 1, radius) && contains(dx + 1, dz - 1, radius) && contains(dx - 1, dz + 1, radius) && contains(dx + 1, dz + 1, radius);
   }

   static List<SceneFootprint.Offset> order(int radius) {
      List<SceneFootprint.Offset> offsets = new ArrayList<>();

      for (int z = -radius; z <= radius + 4; z++) {
         for (int x = -radius - 13; x <= radius; x++) {
            if (contains(x, z, radius)) {
               offsets.add(new SceneFootprint.Offset(x, z));
            }
         }
      }

      offsets.sort(Comparator.comparingInt(SceneFootprint.Offset::ring));
      return List.copyOf(offsets);
   }

   public record Offset(int x, int z) {
      public int ring() {
         return Math.max(Math.abs(this.x), Math.abs(this.z));
      }
   }
}
