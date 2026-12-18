package com.blockclover.relic.place;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public final class LeaveRules {
   private LeaveRules() {
   }

   public static PlaceRun start(PlaceRun run, UUID player, long tick) {
      HashMap<UUID, Long> next = new HashMap<>(run.leavingSince());
      next.put(player, tick);
      return run.withLeaving(next);
   }

   public static PlaceRun cancel(PlaceRun run, UUID player) {
      if (!run.leavingSince().containsKey(player)) {
         return run;
      } else {
         HashMap<UUID, Long> next = new HashMap<>(run.leavingSince());
         next.remove(player);
         return run.withLeaving(next);
      }
   }

   public static boolean channeling(PlaceRun run, UUID player) {
      return run.leavingSince().containsKey(player);
   }

   public static LeaveRules.Done tick(PlaceRulesData rules, PlaceRun run, long tick) {
      ArrayList<UUID> left = new ArrayList<>();
      HashMap<UUID, Long> next = new HashMap<>(run.leavingSince());
      next.entrySet().removeIf(e -> {
         boolean done = tick - e.getValue() >= rules.room().leaveChannelTicks();
         if (done) {
            left.add(e.getKey());
         }

         return done;
      });
      left.sort(null);
      return new LeaveRules.Done(left.isEmpty() ? run : run.withLeaving(next), left);
   }

   public record Done(PlaceRun run, List<UUID> left) {
   }
}
