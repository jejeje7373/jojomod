package com.blockclover.worldevent;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

final class EventFronts {
   private EventFronts() {
   }

   static int radius(String kind) {
      return kind.equals("witch_raid") ? 64 : 44;
   }

   static Vec3 nearest(List<Vec3> posts, Vec3 from) {
      Vec3 best = posts.getFirst();

      for (Vec3 post : posts) {
         if (post.distanceToSqr(from) < best.distanceToSqr(from)) {
            best = post;
         }
      }

      return best;
   }

   static boolean within(Collection<Vec3> posts, Vec3 from, int radius) {
      for (Vec3 post : posts) {
         if (post.distanceToSqr(from) <= radius * radius) {
            return true;
         }
      }

      return false;
   }

   static List<Vec3> nextWave(List<Vec3> posts, Set<Vec3> cleared) {
      return cleared.size() == 1 && posts.size() >= 2 ? posts.stream().filter(p -> !cleared.contains(p)).toList() : posts;
   }

   static Vec3 deploy(List<Vec3> attended, Map<Vec3, Integer> live, int cursor) {
      Vec3 best = attended.get(Math.floorMod(cursor, attended.size()));

      for (int i = 1; i < attended.size(); i++) {
         Vec3 post = attended.get(Math.floorMod(cursor + i, attended.size()));
         if (live.getOrDefault(post, 0) < live.getOrDefault(best, 0)) {
            best = post;
         }
      }

      return best;
   }

   static List<Vec3> sacks(List<Vec3> posts) {
      List<Vec3> ordered = posts.stream().sorted(Comparator.comparingDouble(Vec3::x)).toList();
      Vec3 west = ordered.getFirst();
      Vec3 east = ordered.getLast();
      Vec3 middle = west.lerp(east, 0.5);
      Vec3 stop = ordered.size() < 3 ? west : nearest(ordered.subList(1, ordered.size() - 1), middle);
      return List.of(west, stop, east);
   }
}
