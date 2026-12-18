package com.blockclover.encounter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class FightScopeQa {
   private FightScopeQa() {
   }

   public static Map<String, Object> pair(ServerPlayer a, ServerPlayer b) {
      LinkedHashMap<String, Object> out = new LinkedHashMap<>();
      out.put("can_interact", FightGroups.canInteract(a, b));
      out.put("owner_a", str(FightGroups.owner(a)));
      out.put("owner_b", str(FightGroups.owner(b)));
      out.put("ghost_pair", FightVisibility.ghostPair(a, b));
      out.put("admitted_boss_a", str(FightVisibility.member(a).blockclover$admittedBoss()));
      out.put("admitted_boss_b", str(FightVisibility.member(b).blockclover$admittedBoss()));
      out.put("audience_a", FightVisibility.member(a).blockclover$audience() != null);
      out.put("audience_b", FightVisibility.member(b).blockclover$audience() != null);
      out.put("refused_by", refusedBy(a, b));
      return out;
   }

   private static String refusedBy(ServerPlayer a, ServerPlayer b) {
      if (a.level() != b.level()) {
         return "level";
      } else if (FightVisibility.cooking(a) || FightVisibility.cooking(b)) {
         return "cooking";
      } else if (FightVisibility.serverClaim(b).center() == null && FightVisibility.serverClaim(a).center() == null) {
         UUID left = FightGroups.owner(a);
         UUID right = FightGroups.owner(b);
         if (left != null || right != null) {
            return "owned player claim (owner a=" + left + ", b=" + right + ")";
         } else if (!FightVisibility.ghostPair(a, b)) {
            return "scope ok (Combat.canHarm may still refuse)";
         } else {
            FightVisibility.MemberFields ma = FightVisibility.member(a);
            FightVisibility.MemberFields mb = FightVisibility.member(b);
            return "ghostPair(admittedBoss a="
               + str(ma.blockclover$admittedBoss())
               + " b="
               + str(mb.blockclover$admittedBoss())
               + "; a audience excludes b="
               + (ma.blockclover$audience() != null && !ma.blockclover$audience().includes(b))
               + ", b audience excludes a="
               + (mb.blockclover$audience() != null && !mb.blockclover$audience().includes(a))
               + ")";
         }
      } else {
         return "insideBoss(claim center on a player)";
      }
   }

   private static String str(Object o) {
      return o instanceof Entity e ? e.getType().toShortString() + "#" + e.getId() : (o == null ? null : o.toString());
   }
}
