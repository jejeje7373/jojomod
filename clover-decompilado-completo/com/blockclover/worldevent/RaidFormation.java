package com.blockclover.worldevent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class RaidFormation {
   static final int LAUNCH_INTERVAL = 5;
   static final int MAX_GROUPS = 3;
   static final int MAX_CASTS = 2;
   static final int RETRY_TICKS = 15;

   private RaidFormation() {
   }

   static List<RaidFormation.Seat> plan(List<Vec3> posts, Set<Vec3> staffed, int wave) {
      List<Vec3> attended = posts.stream().filter(staffed::contains).toList();
      int count = Math.min(3, attended.size());
      if (count == 0) {
         return List.of();
      } else {
         int start = attended.size() <= 3 ? 0 : (wave - 1) * 3;
         ArrayList<RaidFormation.Seat> seats = new ArrayList<>(10);

         for (int slot = 0; slot < 6 - count; slot++) {
            for (int i = 0; i < count; i++) {
               seats.add(new RaidFormation.Seat(attended.get((start + i) % attended.size()), slot, false));
            }
         }

         int patrols = Math.min(2, 10 - seats.size());

         for (int slot = 0; slot < patrols; slot++) {
            seats.add(new RaidFormation.Seat(seats.get(slot % count).home(), slot, true));
         }

         return List.copyOf(seats);
      }
   }

   static List<Vec3> patrolStops(Vec3 home, List<Vec3> posts, List<RaidFormation.Seat> plan) {
      List<Vec3> groups = plan.stream().filter(s -> !s.overhead()).map(RaidFormation.Seat::home).distinct().toList();
      return posts.stream()
         .sorted(Comparator.<Vec3>comparingInt(p -> p.equals(home) ? 0 : (groups.contains(p) ? 1 : 2)).thenComparingDouble(home::distanceToSqr))
         .toList();
   }

   @Nullable
   static RaidFormation.Seat next(List<RaidFormation.Seat> plan, Collection<RaidFormation.Seat> active, int remaining, Set<Vec3> retry) {
      if (active.size() < 10 && remaining > 0) {
         int local = 0;
         int patrol = 0;

         for (RaidFormation.Seat s : active) {
            if (s.overhead()) {
               patrol |= 1 << s.slot();
            } else {
               local++;
            }
         }

         for (RaidFormation.Seat seat : plan) {
            if (!retry.contains(seat.home())) {
               if (seat.overhead()) {
                  if (remaining >= 3 && (patrol & 1 << seat.slot()) == 0) {
                     return seat;
                  }
               } else if (local < remaining && !active.contains(seat)) {
                  return seat;
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   record Seat(Vec3 home, int slot, boolean overhead) {
      boolean thread() {
         return !this.overhead && (this.slot == 2 || this.slot == 4);
      }
   }
}
