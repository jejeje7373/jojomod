package com.blockclover.party;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;

public final class FightLoadParties {
   private FightLoadParties() {
   }

   public static void form(ServerPlayer leader, ServerPlayer second, ServerPlayer third) {
      for (ServerPlayer guest : List.of(second, third)) {
         PartyService.apply(leader, PartyPayloads.Action.INVITE, guest.getUUID());
         PartyService.apply(guest, PartyPayloads.Action.ACCEPT, leader.getUUID());
      }

      if (Parties.members(leader).size() != 3 || !Parties.together(leader, second) || !Parties.together(leader, third)) {
         throw new IllegalStateException("Load party formation failed for " + leader.getPlainTextName());
      }
   }
}
