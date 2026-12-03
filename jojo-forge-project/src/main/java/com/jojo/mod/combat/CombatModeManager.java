package com.jojo.mod.combat;

import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.theworld.TheWorldCombatRuntime;
import com.jojo.mod.vampire.VampireCombatHandler;
import com.jojo.mod.vampire.VampireData;
import com.jojo.mod.vampire.skill.VampireSkillRuntime;
import net.minecraft.server.level.ServerPlayer;

public final class CombatModeManager {
   private CombatModeManager() {
   }

   public static void toggle(ServerPlayer player) {
      if (player != null) {
         boolean next = !CombatModeData.isCombatMode(player);
         CombatModeData.setCombatMode(player, next);
         VampireData.setComboIndex(player, 0);
         VampireData.setLastComboTime(player, 0L);
         if (!next) {
            VampireCombatHandler.cancelPendingPunch(player);
            VampireSkillRuntime.clear(player);
            StandManager.cancelCombatActions(player);
            TheWorldCombatRuntime.cancelCombatActionsPreservingTimeStop(player);
         }

         ModNetwork.sendVampireSync(player);
         TheWorldCombatRuntime.sendSync(player);
         if (VampireData.isVampire(player)) {
            ModNetwork.sendPlayerAnimationToTracking(player, next ? "vampire_combat_on" : "vampire_combat_off");
         }
      }
   }
}
