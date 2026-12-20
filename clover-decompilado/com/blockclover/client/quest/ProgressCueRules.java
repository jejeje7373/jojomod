package com.blockclover.client.quest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class ProgressCueRules {
   public static final int GAP = 12;
   public static final int LONG_GAP = 40;
   public static final int MAX_AGE = 200;
   public static final int GATE_COOLDOWN = 200;
   private static final Set<String> LONG = Set.of("level_up", "quest_done", "event_start", "quest_new");
   private static final Set<String> COVERS_STEP = Set.of("quest_done", "quest_started", "offer", "hidden_found", "event_started");
   private final List<ProgressCueRules.Pending> queue = new ArrayList<>();
   private final Set<String> batch = new HashSet<>();
   private long batchTick = Long.MIN_VALUE;
   private long lastAt = -4611686018427387904L;
   private long lastLongAt = -4611686018427387904L;
   private long lastGateAt = -4611686018427387904L;

   @Nullable
   public static String cueOf(String toastKind) {
      return switch (toastKind) {
         case "quest_done" -> "quest_done";
         case "quest_started", "offer", "hidden_found" -> "quest_new";
         case "event_started" -> "event_start";
         case "gate_held" -> "gate";
         case "item", "gift", "loot" -> "receipt";
         case "drop" -> "drop_pickup";
         default -> null;
      };
   }

   public void noticed(String kind, long tick) {
      if (tick != this.batchTick) {
         this.flush();
         this.batchTick = tick;
      }

      this.batch.add(kind);
   }

   public void request(String cue, long tick) {
      if (!cue.equals("gate") || tick - this.lastGateAt >= 200L) {
         for (ProgressCueRules.Pending p : this.queue) {
            if (p.cue.equals(cue)) {
               return;
            }
         }

         this.queue.add(new ProgressCueRules.Pending(cue, tick));
      }
   }

   @Nullable
   public String poll(long tick, boolean blocked) {
      if (tick > this.batchTick) {
         this.flush();
      }

      this.queue.removeIf(p -> tick - p.tick > 200L);
      if (!blocked && !this.queue.isEmpty()) {
         String cue = this.queue.get(0).cue;
         if (tick - this.lastAt >= 12L && (!LONG.contains(cue) || tick - this.lastLongAt >= 40L)) {
            this.queue.remove(0);
            this.lastAt = tick;
            if (LONG.contains(cue)) {
               this.lastLongAt = tick;
            }

            if (cue.equals("gate")) {
               this.lastGateAt = tick;
            }

            return cue;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public void clear() {
      this.queue.clear();
      this.batch.clear();
      this.batchTick = Long.MIN_VALUE;
      this.lastAt = -4611686018427387904L;
      this.lastLongAt = -4611686018427387904L;
      this.lastGateAt = -4611686018427387904L;
   }

   public int waiting() {
      return this.queue.size();
   }

   private void flush() {
      if (this.batch.contains("step_done") && this.batch.stream().noneMatch(COVERS_STEP::contains)) {
         this.request("task_done", this.batchTick);
      }

      this.batch.clear();
   }

   private record Pending(String cue, long tick) {
   }
}
