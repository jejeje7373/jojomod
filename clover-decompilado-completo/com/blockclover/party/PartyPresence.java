package com.blockclover.party;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

final class PartyPresence {
   private final Set<UUID> onlineMembers = new HashSet<>();
   private final Map<UUID, Long> awaySince = new HashMap<>();

   void restoreLeader(UUID leader, long now) {
      this.awaySince.put(leader, now);
   }

   void sync(PartyBook book, UUID member, boolean online) {
      boolean seated = book.partyOf(member).isPresent();
      if (online && seated) {
         this.onlineMembers.add(member);
      } else {
         this.onlineMembers.remove(member);
      }

      if (online || !seated) {
         this.awaySince.remove(member);
      }
   }

   void leave(PartyBook book, UUID member, long now) {
      this.onlineMembers.remove(member);
      if (book.partyOf(member).isPresent()) {
         this.awaySince.put(member, now);
      } else {
         this.awaySince.remove(member);
      }
   }

   @Nullable
   Long awaySince(UUID member) {
      return this.awaySince.get(member);
   }

   Map<UUID, PartyBook.Party> onlineParties(PartyBook book) {
      if (this.onlineMembers.isEmpty()) {
         return Map.of();
      } else {
         Map<UUID, PartyBook.Party> parties = new HashMap<>();

         for (UUID member : this.onlineMembers) {
            book.partyOf(member).ifPresent(party -> parties.put(party.id(), party));
         }

         return parties;
      }
   }

   void clear() {
      this.onlineMembers.clear();
      this.awaySince.clear();
   }
}
