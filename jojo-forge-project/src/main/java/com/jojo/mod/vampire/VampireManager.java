package com.jojo.mod.vampire;

import com.jojo.mod.JojoMod;
import com.jojo.mod.combat.CombatModeManager;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.vampire.skill.VampireSkillRuntime;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class VampireManager {
   private VampireManager() {
   }

   public static void makeVampire(ServerPlayer player) {
      if (player != null) {
         VampireData.setVampire(player, true);
         VampireData.resetCombat(player);
         VampireData.setCombatMode(player, true);
         VampireData.setComboIndex(player, 0);
         VampireData.setLastComboTime(player, 0L);
         VampireCombatHandler.cancelPendingPunch(player);
         VampireSkillRuntime.clear(player);
         sync(player);
         player.displayClientMessage(Component.translatable("message.jojo.vampire_awakened"), true);
         JojoMod.LOGGER.info("[Vampire] {} became a vampire", player.getName().getString());
      }
   }

   public static void toggleCombatMode(ServerPlayer player) {
      CombatModeManager.toggle(player);
   }

   public static void resetVampire(ServerPlayer player) {
      if (player != null) {
         boolean wasVampire = VampireData.isVampire(player);
         VampireData.clearVampire(player);
         VampireCombatHandler.cancelPendingPunch(player);
         VampireSkillRuntime.clear(player);
         sync(player);
         if (wasVampire) {
            player.displayClientMessage(Component.translatable("message.jojo.vampire_reset"), true);
            JojoMod.LOGGER.info("[Vampire] {} vampire state reset", player.getName().getString());
         } else {
            player.displayClientMessage(Component.translatable("message.jojo.vampire_reset_not_vampire"), true);
         }
      }
   }

   public static void sync(ServerPlayer player) {
      if (player != null) {
         ModNetwork.sendVampireSync(player);
      }
   }
}
