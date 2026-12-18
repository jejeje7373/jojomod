package com.blockclover.relic;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

public final class RelicRunRules {
   private RelicRunRules() {
   }

   public static RelicRunRules.Entry enter(
      RelicRuns runs,
      String dungeonId,
      RelicRun.Kind kind,
      UUID player,
      Collection<UUID> roster,
      Optional<RelicState.Lockout> lockout,
      long nowMs,
      long graceMs,
      String newRunId
   ) {
      if (lockout.isPresent()) {
         return new RelicRunRules.Entry(runs, RelicRunRules.Door.LOCKED, null, lockout.get().untilEpochMs() - nowMs);
      } else {
         runs = outAfterGrace(runs, player, nowMs, graceMs);
         Optional<RelicRun> mine = runs.of(player);
         if (mine.isPresent()) {
            RelicRun r = mine.get();
            if (!r.dungeonId().equals(dungeonId)) {
               return new RelicRunRules.Entry(runs, RelicRunRules.Door.IN_OTHER_RUN, null, 0L);
            } else if (r.dead().contains(player)) {
               return new RelicRunRules.Entry(runs, RelicRunRules.Door.DIED_HERE, null, 0L);
            } else {
               return r.alive().contains(player)
                  ? new RelicRunRules.Entry(runs, RelicRunRules.Door.ALREADY_INSIDE, r.runId(), 0L)
                  : new RelicRunRules.Entry(runs.put(back(r, player)), RelicRunRules.Door.REJOINED, r.runId(), 0L);
            }
         } else {
            for (RelicRun r : runs.runs().values()) {
               if (r.running() && r.dungeonId().equals(dungeonId) && r.members().stream().anyMatch(roster::contains)) {
                  return new RelicRunRules.Entry(
                     runs.put(r.with(add(r.members(), player), add(r.alive(), player), r.away(), r.dead(), r.state())),
                     RelicRunRules.Door.JOINED,
                     r.runId(),
                     0L
                  );
               }
            }

            RelicRun run = new RelicRun(newRunId, dungeonId, kind, Set.of(player), Set.of(player), Map.of(), Set.of(), nowMs, RelicRun.State.RUNNING);
            return new RelicRunRules.Entry(runs.put(run), RelicRunRules.Door.STARTED, newRunId, 0L);
         }
      }
   }

   public static RelicRunRules.Death died(RelicRuns runs, UUID player, RelicRulesData rules, long nowMs) {
      Optional<RelicRun> mine = runs.of(player);
      if (!mine.isEmpty() && mine.get().alive().contains(player)) {
         RelicRun r = mine.get();
         long ms = rules.lockouts(r.kind()).deathMs();
         RelicRun next = settle(r.with(remove(r.members(), player), remove(r.alive(), player), r.away(), add(r.dead(), player), r.state()));
         return new RelicRunRules.Death(runs.put(next), ms > 0L ? nowMs + ms : 0L, next.running() ? null : next);
      } else {
         return new RelicRunRules.Death(runs, 0L, null);
      }
   }

   public static RelicRuns left(RelicRuns runs, UUID player, long nowMs) {
      Optional<RelicRun> mine = runs.of(player);
      if (!mine.isEmpty() && mine.get().alive().contains(player)) {
         RelicRun r = mine.get();
         HashMap<UUID, Long> away = new HashMap<>(r.away());
         away.put(player, nowMs);
         return runs.put(r.with(r.members(), remove(r.alive(), player), away, r.dead(), r.state()));
      } else {
         return runs;
      }
   }

   public static RelicRunRules.Relog relogged(RelicRuns runs, UUID player, long nowMs, long graceMs) {
      runs = outAfterGrace(runs, player, nowMs, graceMs);
      Optional<RelicRun> mine = runs.of(player);
      return !mine.isEmpty() && mine.get().away().containsKey(player)
         ? new RelicRunRules.Relog(runs.put(back(mine.get(), player)), true)
         : new RelicRunRules.Relog(runs, false);
   }

   private static RelicRuns outAfterGrace(RelicRuns runs, UUID player, long nowMs, long graceMs) {
      Optional<RelicRun> mine = runs.of(player);
      if (mine.isEmpty()) {
         return runs;
      } else {
         RelicRun r = mine.get();
         Long leftAt = r.away().get(player);
         if (leftAt != null && nowMs - leftAt > graceMs) {
            HashMap<UUID, Long> away = new HashMap<>(r.away());
            away.remove(player);
            return runs.put(settle(r.with(remove(r.members(), player), r.alive(), away, r.dead(), r.state())));
         } else {
            return runs;
         }
      }
   }

   public static RelicRunRules.Win won(RelicRuns runs, String runId, RelicRulesData rules, long nowMs, Function<UUID, List<String>> optionsFor) {
      RelicRun r = runs.runs().get(runId);
      if (r != null && r.running()) {
         long until = nowMs + rules.lockouts(r.kind()).winMs();
         ArrayList<RelicRunRules.Award> awards = new ArrayList<>();

         for (UUID p : r.alive().stream().sorted().toList()) {
            List<String> options = optionsFor.apply(p);
            RelicState.PendingPick pick = options.isEmpty() ? null : new RelicState.PendingPick(runId + ":" + p, r.dungeonId(), options);
            awards.add(new RelicRunRules.Award(p, pick, until));
         }

         return new RelicRunRules.Win(runs.put(r.with(r.members(), r.alive(), r.away(), r.dead(), RelicRun.State.WON)), awards);
      } else {
         return new RelicRunRules.Win(runs, List.of());
      }
   }

   public static List<String> offer(List<String> pool, RelicState state, int count) {
      return pool.stream().filter(id -> !state.owns(id)).limit(Math.max(0, count)).toList();
   }

   public static RelicState award(RelicState state, String dungeonId, RelicRunRules.Award award) {
      RelicState next = award.pick() == null ? state : state.addPick(award.pick());
      return award.lockoutUntil() > 0L ? next.lockout(dungeonId, award.lockoutUntil(), RelicState.Reason.WIN) : next;
   }

   public static RelicRunRules.Expiry expire(RelicRuns runs, long nowMs, long graceMs) {
      HashMap<String, RelicRun> keep = new HashMap<>();
      ArrayList<RelicRun> failed = new ArrayList<>();
      ArrayList<RelicRun> won = new ArrayList<>();

      for (RelicRun r : runs.runs().values()) {
         if (r.state() == RelicRun.State.WON) {
            won.add(r);
         }

         if (r.running()) {
            HashSet<UUID> members = new HashSet<>(r.members());
            HashMap<UUID, Long> away = new HashMap<>(r.away());
            away.entrySet().removeIf(e -> {
               boolean out = nowMs - e.getValue() > graceMs;
               if (out) {
                  members.remove(e.getKey());
               }

               return out;
            });
            RelicRun next = settle(r.with(members, r.alive(), away, r.dead(), r.state()));
            if (next.running()) {
               keep.put(next.runId(), next);
            } else {
               failed.add(next);
            }
         }
      }

      return new RelicRunRules.Expiry(new RelicRuns(keep), failed, won);
   }

   public static RelicRunRules.Expiry onLoad(RelicRuns saved) {
      ArrayList<RelicRun> failed = new ArrayList<>();

      for (RelicRun r : saved.runs().values()) {
         if (r.running()) {
            failed.add(r.with(r.members(), Set.of(), Map.of(), r.dead(), RelicRun.State.FAILED));
         }
      }

      return new RelicRunRules.Expiry(RelicRuns.EMPTY, failed, List.of());
   }

   private static RelicRun settle(RelicRun r) {
      return r.running() && r.alive().isEmpty() && r.away().isEmpty() ? r.with(r.members(), r.alive(), r.away(), r.dead(), RelicRun.State.FAILED) : r;
   }

   private static RelicRun back(RelicRun r, UUID player) {
      HashMap<UUID, Long> away = new HashMap<>(r.away());
      away.remove(player);
      return r.with(r.members(), add(r.alive(), player), away, r.dead(), r.state());
   }

   private static Set<UUID> add(Set<UUID> set, UUID id) {
      HashSet<UUID> next = new HashSet<>(set);
      next.add(id);
      return next;
   }

   private static Set<UUID> remove(Set<UUID> set, UUID id) {
      HashSet<UUID> next = new HashSet<>(set);
      next.remove(id);
      return next;
   }

   public record Award(UUID player, @Nullable RelicState.PendingPick pick, long lockoutUntil) {
   }

   public record Death(RelicRuns runs, long lockoutUntil, @Nullable RelicRun failed) {
   }

   public static enum Door {
      STARTED,
      JOINED,
      REJOINED,
      ALREADY_INSIDE,
      LOCKED,
      IN_OTHER_RUN,
      DIED_HERE;
   }

   public record Entry(RelicRuns runs, RelicRunRules.Door door, @Nullable String runId, long remainingMs) {
      public boolean admitted() {
         return this.runId != null;
      }
   }

   public record Expiry(RelicRuns runs, List<RelicRun> failed, List<RelicRun> won) {
   }

   public record Relog(RelicRuns runs, boolean entrance) {
   }

   public record Win(RelicRuns runs, List<RelicRunRules.Award> awards) {
   }
}
