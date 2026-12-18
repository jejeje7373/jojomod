package com.blockclover.worldevent;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class WorldEventAllyRules {
   public static final long TRUCE_MS = 5000L;

   private WorldEventAllyRules() {
   }

   public static boolean allied(boolean rallyActive, Set<UUID> enlisted, UUID a, UUID b) {
      return rallyActive && !a.equals(b) && enlisted.contains(a) && enlisted.contains(b);
   }

   public static boolean canEnlist(boolean rallyActive, boolean eligible, boolean inRecentPvp) {
      return rallyActive && eligible && !inRecentPvp;
   }

   public static void startLeaveTruce(List<WorldEventAllyRules.Truce> truces, UUID leaver, Collection<UUID> others, long now) {
      Set<UUID> group = new HashSet<>(others);
      group.remove(leaver);
      if (!group.isEmpty()) {
         truces.add(new WorldEventAllyRules.Truce(leaver, group, now + 5000L));
      }
   }

   public static void startFinishTruce(List<WorldEventAllyRules.Truce> truces, Collection<UUID> enlisted, long now) {
      if (enlisted.size() >= 2) {
         truces.add(new WorldEventAllyRules.Truce(null, Set.copyOf(enlisted), now + 5000L));
      }
   }

   public static boolean inTruce(List<WorldEventAllyRules.Truce> truces, UUID a, UUID b, long now) {
      if (!truces.isEmpty() && !a.equals(b)) {
         for (WorldEventAllyRules.Truce truce : truces) {
            if (truce.matches(a, b, now)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static void prune(List<WorldEventAllyRules.Truce> truces, long now) {
      truces.removeIf(t -> t.until() <= now);
   }

   public record Truce(@Nullable UUID leaver, Set<UUID> group, long until) {
      public Truce(@Nullable UUID leaver, Set<UUID> group, long until) {
         group = Set.copyOf(group);
         this.leaver = leaver;
         this.group = group;
         this.until = until;
      }

      boolean matches(UUID a, UUID b, long now) {
         if (this.until <= now || a.equals(b)) {
            return false;
         } else {
            return this.leaver == null
               ? this.group.contains(a) && this.group.contains(b)
               : this.leaver.equals(a) && this.group.contains(b) || this.leaver.equals(b) && this.group.contains(a);
         }
      }
   }
}
