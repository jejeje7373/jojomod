package com.blockclover.quest.site;

import com.blockclover.encounter.FightGroups;
import com.blockclover.party.Parties;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

final class EncounterRoster {
   @Nullable
   private Set<UUID> members;

   <T> T spawn(ServerPlayer owner, Supplier<T> create) {
      Set<UUID> scope = this.members == null ? Set.copyOf(Parties.roster(owner.getUUID())) : this.members;
      T result = FightGroups.withRoster(owner.getUUID(), scope, create);
      if (result != null) {
         this.members = scope;
      }

      return result;
   }

   void inherit(Set<UUID> fromFight) {
      if (this.members == null) {
         this.members = Set.copyOf(fromFight);
      }
   }

   List<ServerPlayer> online(ServerPlayer player) {
      return this.members == null
         ? Parties.members(player)
         : this.members.stream().<ServerPlayer>map(player.level().getServer().getPlayerList()::getPlayer).filter(Objects::nonNull).toList();
   }

   void end() {
      this.members = null;
   }
}
