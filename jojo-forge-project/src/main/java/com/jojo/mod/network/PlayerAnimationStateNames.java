package com.jojo.mod.network;

import java.util.Set;

public final class PlayerAnimationStateNames {
   public static final String STOP = "__jojo_state_stop__";
   public static final String STONE_MASK_EQUIP = "stone_mask_equip";
   public static final String STAND_ARROW_USE = "stand_arrow_use";
   private static final Set<String> ALLOWED = Set.of(
      "__jojo_state_stop__",
      "idle",
      "run_w",
      "walk_w",
      "walk_a",
      "walk_d",
      "walk_s",
      "tusk_idle",
      "tusk_walk_w",
      "tusk_walk_a",
      "tusk_walk_d",
      "tusk_walk_s",
      "stone_mask_equip",
      "stand_arrow_use"
   );

   private PlayerAnimationStateNames() {
   }

   public static boolean isAllowed(String animationName) {
      return animationName != null && ALLOWED.contains(animationName);
   }

   public static boolean isPersistentState(String animationName) {
      return animationName != null && !"__jojo_state_stop__".equals(animationName) && ALLOWED.contains(animationName);
   }
}
