package com.jojo.mod.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public final class CombatModeData {
   private static final String KEY_COMBAT_MODE = "jojo.combat_mode";
   private static final String LEGACY_VAMPIRE_COMBAT_MODE = "jojo.vampire_combat_mode";

   private CombatModeData() {
   }

   public static boolean isCombatMode(Player player) {
      if (player == null) {
         return false;
      } else {
         CompoundTag tag = player.getPersistentData();
         return tag.contains("jojo.combat_mode") ? tag.getBoolean("jojo.combat_mode") : tag.getBoolean("jojo.vampire_combat_mode");
      }
   }

   public static void setCombatMode(Player player, boolean value) {
      if (player != null) {
         CompoundTag tag = player.getPersistentData();
         tag.putBoolean("jojo.combat_mode", value);
         tag.remove("jojo.vampire_combat_mode");
      }
   }

   public static void reset(Player player) {
      setCombatMode(player, false);
   }
}
