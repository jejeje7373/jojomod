package com.jojo.mod.race;

import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.spin.SpinHorseController;
import com.jojo.mod.spin.SpinRuntime;
import com.jojo.mod.vampire.VampireData;
import com.jojo.mod.vampire.VampireManager;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class RaceManager {
   private RaceManager() {
   }

   public static Set<RaceType> getAssignedRaces(Player player) {
      EnumSet<RaceType> races = EnumSet.noneOf(RaceType.class);
      if (player == null) {
         return races;
      } else {
         if (VampireData.isVampire(player)) {
            races.add(RaceType.VAMPIRE);
         }

         if (SpinData.isSpinUser(player)) {
            races.add(RaceType.SPIN);
         }

         return races;
      }
   }

   public static Optional<RaceType> getRace(Player player) {
      Set<RaceType> races = getAssignedRaces(player);
      return races.size() != 1 ? Optional.empty() : Optional.of(races.iterator().next());
   }

   public static boolean hasConflictingRaceData(Player player) {
      return getAssignedRaces(player).size() > 1;
   }

   public static boolean grantRace(ServerPlayer player, RaceType race) {
      if (player != null && race != null) {
         Set<RaceType> before = getAssignedRaces(player);
         if (before.size() == 1 && before.contains(race)) {
            return false;
         } else {
            switch (race) {
               case VAMPIRE:
                  grantVampire(player);
                  break;
               case SPIN:
                  grantSpin(player);
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean removeRace(ServerPlayer player) {
      if (player == null) {
         return false;
      } else {
         boolean hadVampire = VampireData.isVampire(player);
         boolean hadSpinData = SpinData.hasAnyData(player);
         if (!hadVampire && !hadSpinData) {
            return false;
         } else {
            if (hadVampire) {
               VampireManager.resetVampire(player);
            }

            if (hadSpinData) {
               clearSpinRace(player, true);
            }

            return true;
         }
      }
   }

   private static void grantVampire(ServerPlayer player) {
      boolean alreadyVampire = VampireData.isVampire(player);
      if (SpinData.hasAnyData(player)) {
         clearSpinRace(player, false);
      }

      if (alreadyVampire) {
         VampireManager.sync(player);
      } else {
         VampireManager.makeVampire(player);
      }
   }

   private static void grantSpin(ServerPlayer player) {
      if (VampireData.isVampire(player)) {
         VampireManager.resetVampire(player);
      } else {
         CombatModeData.setCombatMode(player, false);
      }

      SpinRuntime.clear(player);
      SpinHorseController.clear(player);
      SpinData.setHorseSpin(player, 0);
      SpinData.setSpinUser(player, true);
      ModNetwork.sendSpinSync(player);
   }

   private static void clearSpinRace(ServerPlayer player, boolean clearCombatMode) {
      SpinRuntime.clear(player);
      SpinHorseController.clear(player);
      SpinData.clearAll(player);
      if (clearCombatMode) {
         CombatModeData.setCombatMode(player, false);
      }

      ModNetwork.sendSpinSync(player);
   }
}
