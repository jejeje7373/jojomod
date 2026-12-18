package com.blockclover.quest.site;

import com.blockclover.encounter.FightGroups;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class PartyEncounterSites {
   private static final Map<Object, PartyEncounterSites.Orphan> ORPHANS = new IdentityHashMap<>();

   private PartyEncounterSites() {
   }

   static boolean retain(Object encounter, ServerPlayer owner, List<? extends Entity> actors, Runnable cleanup) {
      List<? extends Entity> live = actors.stream().filter(PartyEncounterSites::live).toList();
      PartyEncounterSites.Orphan orphan = new PartyEncounterSites.Orphan(owner.getUUID(), live, cleanup);
      if (!hasHelper(orphan)) {
         return false;
      } else {
         ORPHANS.put(encounter, orphan);
         return true;
      }
   }

   private static boolean hasHelper(PartyEncounterSites.Orphan orphan) {
      return helperPresent(orphan.owner, orphan.actors);
   }

   static boolean helperPresent(UUID owner, Iterable<? extends Entity> actors) {
      for (Entity actor : actors) {
         if (live(actor) && FightGroups.participants(actor).stream().anyMatch(p -> !p.getUUID().equals(owner))) {
            return true;
         }
      }

      return false;
   }

   static void tickOrphans(MinecraftServer server) {
      if (!ORPHANS.isEmpty() && server.getTickCount() % 20 == 0) {
         ArrayList<Runnable> expired = new ArrayList<>();
         ORPHANS.values()
            .removeIf(
               orphan -> {
                  ServerPlayer owner = server.getPlayerList().getPlayer(orphan.owner);
                  if (owner != null
                     && owner.isAlive()
                     && orphan.actors.stream().anyMatch(a -> live(a) && a.level() == owner.level() && a.distanceToSqr(owner) <= 2304.0)) {
                     return true;
                  } else if (hasHelper(orphan)) {
                     return false;
                  } else {
                     expired.add(orphan.cleanup);
                     return true;
                  }
               }
            );
         expired.forEach(Runnable::run);
      }
   }

   static void stop() {
      ORPHANS.clear();
   }

   static List<ServerPlayer> present(ServerLevel level, Set<UUID> roster, Vec3 at) {
      return roster.stream()
         .<ServerPlayer>map(level.getServer().getPlayerList()::getPlayer)
         .filter(member -> member != null && member.level() == level && member.isAlive() && !member.isSpectator() && member.distanceToSqr(at) <= 2304.0)
         .toList();
   }

   static boolean creditedBlow(List<ServerPlayer> present, @Nullable UUID killer) {
      return killer != null && present.stream().anyMatch(member -> killer.equals(member.getUUID()));
   }

   static boolean hostedByPeer(ServerPlayer player, boolean ownLive, BiPredicate<UUID, Entity> isMatchingActor) {
      return !ownLive && FightGroups.hasSharedSiteActor(player, isMatchingActor);
   }

   static boolean live(Entity actor) {
      return actor.isAlive() && !actor.isRemoved();
   }

   private record Orphan(UUID owner, List<? extends Entity> actors, Runnable cleanup) {
   }
}
