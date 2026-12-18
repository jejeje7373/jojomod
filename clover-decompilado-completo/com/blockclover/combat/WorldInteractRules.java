package com.blockclover.combat;

import java.util.Set;

public final class WorldInteractRules {
   private static final Set<String> INTERACTIVE_DRILL_PROPS = Set.of(
      "training_log",
      "road_cart_wheel",
      "hollo_pouch",
      "road_goods_bundle",
      "road_venison",
      "road_iron_deposit",
      "encounter_broken_cart",
      "encounter_grain_sacks",
      "encounter_wrapped_parcel",
      "encounter_cart_pin",
      "encounter_map_scroll",
      "encounter_bramble_hedge"
   );
   private static final Set<String> INTERACTIVE_QUEST_BEASTS = Set.of("road_lost_pup", "road_wolf_parent");
   public static final double NEAR_SHOULDER_BACK = 0.65;

   private WorldInteractRules() {
   }

   public static boolean isInteractiveDrillProp(String propId) {
      return propId != null && INTERACTIVE_DRILL_PROPS.contains(propId);
   }

   public static boolean isInteractiveQuestBeast(String npcId) {
      return npcId != null && INTERACTIVE_QUEST_BEASTS.contains(npcId);
   }

   public static boolean isTalkingNpc(boolean silent, String npcId) {
      return silent && npcId != null && !npcId.isEmpty();
   }

   public static boolean isTownResident(boolean silent, String npcId) {
      return !silent && (npcId == null || npcId.isEmpty());
   }

   public static boolean isDungeonGateBlock(String namespace, String path) {
      return "blockclover".equals(namespace) && path != null && path.startsWith("dungeon_gate_") && !path.startsWith("dungeon_gate_frame");
   }

   public static boolean allowsBlockActivation(boolean sneaking, boolean mainHandEmpty, boolean offhandEmpty, boolean protectedHage) {
      return !sneaking || mainHandEmpty && offhandEmpty || protectedHage;
   }

   public static boolean shouldYieldCombatUse(boolean talking, boolean farmingClaimed, boolean interactableTarget) {
      return talking || farmingClaimed || interactableTarget;
   }

   public static boolean allowsGuardTick(boolean enabled, boolean useDown, boolean yieldedUse, boolean alreadyGuarding, boolean interactableTarget) {
      return enabled && useDown && !yieldedUse ? alreadyGuarding || !interactableTarget : false;
   }

   public static boolean acceptNearShoulderHit(boolean entityHit, boolean interactableBlock, double distanceFromEyeSq, double maxRange) {
      return !entityHit && !interactableBlock ? false : maxRange > 0.0 && distanceFromEyeSq < maxRange * maxRange;
   }
}
