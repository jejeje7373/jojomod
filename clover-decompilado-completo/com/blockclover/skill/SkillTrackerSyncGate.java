package com.blockclover.skill;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

final class SkillTrackerSyncGate {
   private final Map<UUID, SkillTrackerSyncGate.Snapshot> lastSent = new HashMap<>();

   boolean markIfChanged(UUID playerId, SkillTrackerSyncGate.Snapshot next) {
      Objects.requireNonNull(playerId, "playerId");
      Objects.requireNonNull(next, "next");
      SkillTrackerSyncGate.Snapshot previous = this.lastSent.get(playerId);
      if (next.equals(previous)) {
         return false;
      } else {
         this.lastSent.put(playerId, next);
         return true;
      }
   }

   void recordSent(UUID playerId, SkillTrackerSyncGate.Snapshot sent) {
      Objects.requireNonNull(playerId, "playerId");
      Objects.requireNonNull(sent, "sent");
      this.lastSent.put(playerId, sent);
   }

   void invalidate(UUID playerId) {
      if (playerId != null) {
         this.lastSent.remove(playerId);
      }
   }

   void clear() {
      this.lastSent.clear();
   }

   int size() {
      return this.lastSent.size();
   }

   record Snapshot(int entityId, boolean enabled, String book, Set<String> nodes) {
      Snapshot(int entityId, boolean enabled, String book, Set<String> nodes) {
         book = book == null ? "" : book;
         nodes = nodes == null ? Set.of() : Set.copyOf(nodes);
         this.entityId = entityId;
         this.enabled = enabled;
         this.book = book;
         this.nodes = nodes;
      }

      static SkillTrackerSyncGate.Snapshot of(int entityId, boolean enabled, SkillBuild active) {
         Objects.requireNonNull(active, "active");
         return new SkillTrackerSyncGate.Snapshot(entityId, enabled, active.book(), active.nodes());
      }
   }
}
