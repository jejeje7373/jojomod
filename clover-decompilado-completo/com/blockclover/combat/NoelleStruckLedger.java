package com.blockclover.combat;

import com.blockclover.magic.NoelleSkillRules;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class NoelleStruckLedger {
   private final Map<UUID, Map<UUID, Long>> hits = new HashMap<>();
   private long prunedAt = Long.MIN_VALUE;

   void record(UUID attacker, UUID victim, long now) {
      if (now != this.prunedAt) {
         this.prunedAt = now;
         this.prune(now);
      }

      this.hits.computeIfAbsent(attacker, ignored -> new HashMap<>()).put(victim, now);
   }

   Map<UUID, Long> victimsOf(UUID attacker) {
      Map<UUID, Long> victims = this.hits.get(attacker);
      return victims == null ? Map.of() : Collections.unmodifiableMap(victims);
   }

   void prune(long now) {
      if (!this.hits.isEmpty()) {
         this.hits.values().removeIf(victims -> {
            victims.values().removeIf(t -> !NoelleSkillRules.struckLedgerKeeps(now, t));
            return victims.isEmpty();
         });
      }
   }

   void forget(UUID attacker) {
      this.hits.remove(attacker);
   }

   void clear() {
      this.hits.clear();
   }

   boolean isEmpty() {
      return this.hits.isEmpty();
   }
}
