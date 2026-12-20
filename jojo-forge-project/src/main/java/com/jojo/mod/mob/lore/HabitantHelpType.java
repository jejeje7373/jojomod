package com.jojo.mod.mob.lore;

import java.util.Locale;
import javax.annotation.Nullable;

/**
 * Functional gameplay service provided by each of the 20 procedural Habitante professions.
 */
public enum HabitantHelpType {
   // Amigables (7)
   HEAL_HORSE,
   FEED_PLAYER,
   WATER_AND_HEAT_RESIST,
   HEAL_AND_CLEANSE,
   REST_AND_TEA,
   MORALE_SONG,
   RACE_SCOUT_REPORT,

   // Neutrales (7)
   REPAIR_MAINHAND,
   CARTOGRAPHER_NAV,
   PRESS_INTEL,
   SUPPLY_SWAP_ARROWS,
   BET_LUCK_PAYOUT,
   CARPENTER_WOOD,
   MINER_ORE,

   // Antipaticos (6)
   COMBAT_DRILL_BUFF,
   BANDIT_ESCORT_ASSIST,
   HORSE_FEED_PACK,
   PROSPECTOR_GOLD,
   NIGHT_WATCH_BUFF,
   APOTHECARY_TONIC;

   @Nullable
   public static HabitantHelpType byName(@Nullable String name) {
      if (name == null || name.isBlank()) {
         return null;
      }
      String norm = name.trim().toUpperCase(Locale.ROOT);
      for (HabitantHelpType type : values()) {
         if (type.name().equals(norm)) {
            return type;
         }
      }
      return null;
   }
}
