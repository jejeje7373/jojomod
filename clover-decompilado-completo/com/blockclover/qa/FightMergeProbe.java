package com.blockclover.qa;

import com.blockclover.combat.Combat;
import com.blockclover.encounter.FightWireAudit;
import com.blockclover.quest.site.Encounters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

final class FightMergeProbe {
   private static final Set<String> KITS = Set.of("chain_bandit", "asta_ally", "yuno_ally");
   private final Map<Integer, FightMergeProbe.Actor> actors = new LinkedHashMap<>();
   private final Map<UUID, Set<Integer>> before = new LinkedHashMap<>();
   private Map<String, Object> report = Map.of();

   void begin(List<ServerPlayer> players, List<Mob> bosses) {
      this.actors.clear();
      this.before.clear();
      ChunkMap tracking = players.getFirst().level().getChunkSource().chunkMap;

      for (ServerPlayer p : players) {
         this.before.put(p.getUUID(), new HashSet<>());
      }

      for (Mob boss : bosses) {
         UUID owner = Combat.claimOf(boss).owner();
         List<Mob> cast = new ArrayList<>(Encounters.companions(owner, boss));
         cast.add(boss);

         for (Mob npc : cast) {
            if (npc.isAlive() && !npc.isRemoved()) {
               this.actors.put(npc.getId(), new FightMergeProbe.Actor(Combat.kitOf(npc), owner));

               for (ServerPlayer viewer : tracking.getPlayersWatching(npc)) {
                  Set<Integer> visible = this.before.get(viewer.getUUID());
                  if (visible != null) {
                     visible.add(npc.getId());
                  }
               }
            }
         }
      }

      FightWireAudit.watchBodies(this.actors.keySet());
   }

   void finish(List<ServerPlayer> players, List<Mob> survivingBosses, BiConsumer<String, Boolean> check) {
      List<FightWireAudit.BodyChange> events = FightWireAudit.finishWatchingBodies();
      LinkedHashMap<UUID, Set<Integer>> after = new LinkedHashMap<>();

      for (ServerPlayer p : players) {
         Set<Integer> allowed = new HashSet<>();

         for (Mob boss : survivingBosses) {
            if (PersonalFightServerAudit.expectedActor(players, p, boss)) {
               allowed.add(boss.getId());

               for (Mob ally : Encounters.companions(Combat.claimOf(boss).owner(), boss)) {
                  if (ally.isAlive() && !ally.isRemoved()) {
                     allowed.add(ally.getId());
                  }
               }
            }
         }

         after.put(p.getUUID(), allowed);
         Set<Integer> initial = this.before.get(p.getUUID());
         String name = "merge_" + p.getGameProfile().name();
         check.accept(
            name + "_began_with_own_three_bodies",
            this.fullCast(initial)
               && initial.stream()
                  .allMatch(
                     id -> players.stream()
                        .anyMatch(owner -> owner.getUUID().equals(this.actors.get(id).owner()) && PersonalFightServerAudit.originalMembers(players, p, owner))
                  )
         );
         check.accept(name + "_retained_one_original_cast", this.fullCast(allowed) && allowed.equals(initial));
         check.accept(name + "_no_membership_body_churn", events.stream().noneMatch(e -> e.viewer().equals(p.getUUID())));
         FightMergeProbe.WireState wire = replay(p.getUUID(), this.actors, initial, allowed, events);
         check.accept(name + "_never_sent_discarded_body", wire.allowedAdds());
         check.accept(name + "_never_had_two_bodies_for_one_role", wire.noOverlap());
         check.accept(name + "_wire_finished_with_surviving_cast", wire.visible().equals(allowed));
      }

      this.report = Map.of("actors", Map.copyOf(this.actors), "before", Map.copyOf(this.before), "after", after, "orderedPackets", events);
   }

   static FightMergeProbe.WireState replay(
      UUID viewer, Map<Integer, FightMergeProbe.Actor> actors, Set<Integer> initial, Set<Integer> allowed, List<FightWireAudit.BodyChange> events
   ) {
      Set<Integer> visible = new HashSet<>(initial);
      boolean allowedAdds = true;
      boolean noOverlap = true;

      for (FightWireAudit.BodyChange event : events) {
         if (event.viewer().equals(viewer)) {
            int id = event.actor();
            if (event.added()) {
               allowedAdds &= allowed.contains(id);
               visible.add(id);
               String kit = actors.get(id).kit();
               noOverlap &= visible.stream().filter(other -> actors.get(other).kit().equals(kit)).count() == 1L;
            } else {
               visible.remove(id);
            }
         }
      }

      return new FightMergeProbe.WireState(allowedAdds, noOverlap, visible);
   }

   private boolean fullCast(Set<Integer> ids) {
      if (ids.size() == KITS.size() && this.actors.keySet().containsAll(ids)) {
         Set<String> kits = new HashSet<>();

         for (int id : ids) {
            kits.add(this.actors.get(id).kit());
         }

         return KITS.equals(kits);
      } else {
         return false;
      }
   }

   Map<String, Object> report() {
      return this.report;
   }

   record Actor(String kit, UUID owner) {
   }

   record WireState(boolean allowedAdds, boolean noOverlap, Set<Integer> visible) {
   }
}
