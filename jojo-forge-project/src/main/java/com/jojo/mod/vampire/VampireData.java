package com.jojo.mod.vampire;

import com.jojo.mod.combat.CombatModeData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public final class VampireData {
   private static final String KEY_VAMPIRE = "jojo.vampire";
   private static final String KEY_COMBO_INDEX = "jojo.vampire_combo_index";
   private static final String KEY_LAST_COMBO_TIME = "jojo.vampire_last_combo_time";
   private static final String KEY_ATTACK_COOLDOWN = "jojo.vampire_attack_cooldown";
   private static final String KEY_ATTACK_MOVE_LOCK_TICKS = "jojo.vampire_attack_move_lock_ticks";
   private static final String KEY_ATTACK_DASH_TICKS = "jojo.vampire_attack_dash_ticks";
   private static final String KEY_ATTACK_DASH_X = "jojo.vampire_attack_dash_x";
   private static final String KEY_ATTACK_DASH_Z = "jojo.vampire_attack_dash_z";

   private VampireData() {
   }

   public static boolean isVampire(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.vampire");
   }

   public static void setVampire(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.vampire", value);
      }
   }

   public static boolean isCombatMode(Player player) {
      return CombatModeData.isCombatMode(player);
   }

   public static void setCombatMode(Player player, boolean value) {
      CombatModeData.setCombatMode(player, value);
   }

   public static int getComboIndex(Player player) {
      return player == null ? 0 : player.getPersistentData().getInt("jojo.vampire_combo_index");
   }

   public static void setComboIndex(Player player, int value) {
      if (player != null) {
         player.getPersistentData().putInt("jojo.vampire_combo_index", Math.max(0, value));
      }
   }

   public static long getLastComboTime(Player player) {
      return player == null ? 0L : player.getPersistentData().getLong("jojo.vampire_last_combo_time");
   }

   public static void setLastComboTime(Player player, long value) {
      if (player != null) {
         player.getPersistentData().putLong("jojo.vampire_last_combo_time", Math.max(0L, value));
      }
   }

   public static int getAttackCooldown(Player player) {
      return player == null ? 0 : player.getPersistentData().getInt("jojo.vampire_attack_cooldown");
   }

   public static void setAttackCooldown(Player player, int value) {
      if (player != null) {
         player.getPersistentData().putInt("jojo.vampire_attack_cooldown", Math.max(0, value));
      }
   }

   public static void tickAttackCooldown(Player player) {
      int cooldown = getAttackCooldown(player);
      if (cooldown > 0) {
         setAttackCooldown(player, cooldown - 1);
      }
   }

   public static int getAttackMoveLockTicks(Player player) {
      return player == null ? 0 : Math.max(0, player.getPersistentData().getInt("jojo.vampire_attack_move_lock_ticks"));
   }

   public static void setAttackMoveLockTicks(Player player, int value) {
      if (player != null) {
         player.getPersistentData().putInt("jojo.vampire_attack_move_lock_ticks", Math.max(0, value));
      }
   }

   public static int getAttackDashTicks(Player player) {
      return player == null ? 0 : Math.max(0, player.getPersistentData().getInt("jojo.vampire_attack_dash_ticks"));
   }

   public static void setAttackDash(Player player, int ticks, double x, double z) {
      if (player != null) {
         player.getPersistentData().putInt("jojo.vampire_attack_dash_ticks", Math.max(0, ticks));
         player.getPersistentData().putDouble("jojo.vampire_attack_dash_x", x);
         player.getPersistentData().putDouble("jojo.vampire_attack_dash_z", z);
      }
   }

   public static double getAttackDashX(Player player) {
      return player == null ? 0.0 : player.getPersistentData().getDouble("jojo.vampire_attack_dash_x");
   }

   public static double getAttackDashZ(Player player) {
      return player == null ? 0.0 : player.getPersistentData().getDouble("jojo.vampire_attack_dash_z");
   }

   public static void clearAttackMovement(Player player) {
      if (player != null) {
         player.getPersistentData().remove("jojo.vampire_attack_move_lock_ticks");
         player.getPersistentData().remove("jojo.vampire_attack_dash_ticks");
         player.getPersistentData().remove("jojo.vampire_attack_dash_x");
         player.getPersistentData().remove("jojo.vampire_attack_dash_z");
      }
   }

   public static void resetCombat(Player player) {
      setCombatMode(player, false);
      setComboIndex(player, 0);
      setLastComboTime(player, 0L);
      setAttackCooldown(player, 0);
      clearAttackMovement(player);
   }

   public static void clearVampire(Player player) {
      if (player != null) {
         setVampire(player, false);
         resetCombat(player);
      }
   }

   public static void copyPersistentStateAfterClone(Player oldPlayer, Player newPlayer) {
      if (oldPlayer != null && newPlayer != null) {
         CompoundTag oldTag = oldPlayer.getPersistentData();
         CompoundTag newTag = newPlayer.getPersistentData();
         newTag.putBoolean("jojo.vampire", oldTag.getBoolean("jojo.vampire"));
         CombatModeData.setCombatMode(newPlayer, false);
         newTag.putInt("jojo.vampire_combo_index", 0);
         newTag.putLong("jojo.vampire_last_combo_time", 0L);
         newTag.putInt("jojo.vampire_attack_cooldown", 0);
         newTag.remove("jojo.vampire_attack_move_lock_ticks");
         newTag.remove("jojo.vampire_attack_dash_ticks");
         newTag.remove("jojo.vampire_attack_dash_x");
         newTag.remove("jojo.vampire_attack_dash_z");
      }
   }
}
