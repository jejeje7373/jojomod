package com.blockclover.combat;

import com.blockclover.npc.NpcLooks;
import org.jspecify.annotations.Nullable;

public final class FighterLooks {
   private FighterLooks() {
   }

   @Nullable
   public static String look(String kit) {
      return switch (kit) {
         case "boar", "boar_matriarch", "wolf", "road_boar", "road_wolf", "escort_boar", "escort_wolf", "bobcat", "hage_fence_prowler", "hage_ridge_wolf", "hage_rush_matriarch", "hage_den_bobcat" -> null;
         case "road_bandit" -> "road_bandit_front";
         case "hage_camp_ember" -> "road_mage_fire";
         case "hage_camp_gale" -> "road_mage_gale";
         case "asta", "asta_ally", "hage_may_asta" -> "asta";
         case "hage_trial_knight" -> "knight";
         case "yuno", "yuno_ally" -> "yuno";
         case "chain_bandit" -> NpcLooks.has(kit) ? kit : "revchi";
         default -> NpcLooks.has(kit) ? kit : "hage_field_russet";
      };
   }

   public static boolean road(String kit) {
      return kit.startsWith("road_")
         || kit.startsWith("temple_")
         || kit.startsWith("portal_")
         || kit.startsWith("escort_")
         || kit.equals("bobcat")
         || kit.equals("hage_camp_ember")
         || kit.equals("hage_camp_gale")
         || kit.equals("hage_den_bobcat")
         || kit.equals("hage_stronghold_boss");
   }

   public static boolean syncsLoadout(String kit) {
      return road(kit) || kit.equals("hage_may_asta") || kit.equals("hage_trial_knight");
   }

   public static boolean wolf(String kit) {
      return kit.equals("wolf") || kit.equals("hage_fence_prowler") || kit.equals("hage_ridge_wolf");
   }
}
