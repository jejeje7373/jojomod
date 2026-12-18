package com.blockclover.admin;

import com.blockclover.economy.StoreGrant;
import com.blockclover.economy.WalletState;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRuns;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class AdminEventRules {
   private AdminEventRules() {
   }

   static void wallet(WalletState before, WalletState after, AdminEventRules.Counter out) {
      long delta = after.premium() - before.premium();
      if (delta != 0L && !after.history().isEmpty()) {
         WalletState.Entry entry = after.history().getLast();
         if ("purchase".equals(entry.kind())) {
            if (delta >= 0L) {
               return;
            }

            String var7 = entry.subject();

            String product = switch (var7) {
               case "grimoire_reroll" -> "grimoire";
               case "race_reroll" -> "race";
               case "status_reroll" -> "status";
               case "bag", "slot" -> entry.subject();
               default -> "outfit";
            };
            if (product.equals("grimoire") || product.equals("race") || product.equals("status")) {
               out.add("reroll.bought." + product, 1L);
            }

            out.add("essence.out." + product, -delta);
         } else if ("store".equals(entry.subject()) && entry.reference().startsWith("store/")) {
            out.add(delta > 0L ? "essence.in.store" : "essence.out.refund", Math.abs(delta));
         } else if ("grant".equals(entry.kind()) && delta > 0L) {
            out.add("essence.in.admin", delta);
         } else {
            out.add(delta > 0L ? "essence.in.correction" : "essence.out.correction", Math.abs(delta));
         }
      }
   }

   static void drop(RerollRules.Kind kind, AdminEventRules.Counter out) {
      out.add("reroll.drop." + kind.name().toLowerCase(Locale.ROOT), 1L);
   }

   static void pack(StoreGrant delivered, boolean refund, AdminEventRules.Counter out) {
      rolls(refund ? "refund" : "pack", delivered.grimoire(), delivered.race(), delivered.status(), out);
   }

   static void admin(RerollState before, RerollState next, AdminEventRules.Counter out) {
      rolls("admin", next.grimoire() - before.grimoire(), next.race() - before.race(), next.status() - before.status(), out);
   }

   private static void rolls(String source, int grimoire, int race, int status, AdminEventRules.Counter out) {
      if (grimoire > 0) {
         out.add("reroll." + source + ".grimoire", grimoire);
      }

      if (race > 0) {
         out.add("reroll." + source + ".race", race);
      }

      if (status > 0) {
         out.add("reroll." + source + ".status", status);
      }
   }

   static void dungeons(RelicRuns before, RelicRuns after, Set<UUID> winners, AdminEventRules.Result out) {
      for (RelicRun run : before.runs().values()) {
         if (run.running()) {
            RelicRun next = after.runs().get(run.runId());
            if (run != next) {
               for (UUID id : run.members()) {
                  if (next == null || !next.running() || !next.members().contains(id)) {
                     boolean won = next != null && next.state() == RelicRun.State.WON && winners.contains(id);
                     out.record(id, (won ? "dungeon.win." : "dungeon.loss.") + run.dungeonId());
                  }
               }
            }
         }
      }

      for (RelicRun runx : after.runs().values()) {
         if (runx.running()) {
            RelicRun previous = before.runs().get(runx.runId());
            if (runx != previous) {
               for (UUID idx : runx.members()) {
                  if (previous == null || !previous.members().contains(idx)) {
                     out.record(idx, "dungeon.start." + runx.dungeonId());
                  }
               }
            }
         }
      }
   }

   static final class Bosses {
      private final Map<UUID, AdminEventRules.Bosses.Bout> fights = new HashMap<>();
      private final Set<UUID> leaving = new HashSet<>();
      private final Set<UUID> resolved = new HashSet<>();

      void engage(UUID actor, String kit, Set<UUID> players, AdminEventRules.Result out) {
         this.leaving.remove(actor);
         AdminEventRules.Bosses.Bout active = this.fights.computeIfAbsent(actor, ignored -> new AdminEventRules.Bosses.Bout(kit, new HashSet<>()));

         for (UUID player : players) {
            if (active.players.add(player)) {
               out.record(player, "boss.start." + active.kit);
            }
         }
      }

      void left(UUID player, AdminEventRules.Result out) {
         for (AdminEventRules.Bosses.Bout active : this.fights.values()) {
            if (active.players.remove(player)) {
               out.record(player, "boss.loss." + active.kit);
            }
         }
      }

      void defeated(UUID actor, String kit, Set<UUID> winners, boolean playerKill, AdminEventRules.Result out) {
         if (this.resolved.add(actor)) {
            if (playerKill && !this.fights.containsKey(actor)) {
               this.engage(actor, kit, winners, out);
            }

            this.finish(actor, winners, out);
         }
      }

      void finish(UUID actor, Set<UUID> winners, AdminEventRules.Result out) {
         AdminEventRules.Bosses.Bout active = this.fights.remove(actor);
         if (active != null) {
            for (UUID player : winners) {
               if (!active.players.contains(player)) {
                  out.record(player, "boss.start." + active.kit);
               }

               out.record(player, "boss.win." + active.kit);
            }

            for (UUID player : active.players) {
               if (!winners.contains(player)) {
                  out.record(player, "boss.loss." + active.kit);
               }
            }
         }
      }

      void disengage(UUID actor) {
         if (this.fights.containsKey(actor)) {
            this.leaving.add(actor);
         }
      }

      boolean pending() {
         return !this.leaving.isEmpty() || !this.resolved.isEmpty();
      }

      void settle(AdminEventRules.Result out) {
         for (UUID actor : this.leaving) {
            this.finish(actor, Set.of(), out);
         }

         this.leaving.clear();
         this.resolved.clear();
      }

      void clear() {
         this.leaving.clear();
         this.resolved.clear();
         this.fights.clear();
      }

      private record Bout(String kit, Set<UUID> players) {
      }
   }

   @FunctionalInterface
   interface Counter {
      void add(String var1, long var2);
   }

   @FunctionalInterface
   interface Result {
      void record(UUID var1, String var2);
   }
}
