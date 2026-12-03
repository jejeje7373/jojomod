package com.jojo.mod.stand.tusk;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public final class TuskData {
   private static final String PREFIX = "jojo.tusk_";
   private static final String KEY_UNLOCKED_ACT = "jojo.tusk_unlocked_act";
   private static final String KEY_CURRENT_ACT = "jojo.tusk_current_act";
   private static final String KEY_RIGHT_NAILS = "jojo.tusk_right_nails";
   private static final String KEY_LEFT_NAILS = "jojo.tusk_left_nails";
   private static final String KEY_ACTIVE_RIGHT_ARM = "jojo.tusk_active_right_arm";
   private static final String KEY_INITIALIZED = "jojo.tusk_initialized";

   private TuskData() {
   }

   public static int getUnlockedAct(Player player) {
      return player == null ? 0 : Math.max(0, Math.min(4, player.getPersistentData().getInt("jojo.tusk_unlocked_act")));
   }

   public static void setUnlockedAct(Player player, int act) {
      if (player != null) {
         player.getPersistentData().putInt("jojo.tusk_unlocked_act", Math.max(0, Math.min(4, act)));
         if (getCurrentAct(player) <= 0 && act > 0) {
            setCurrentAct(player, 1);
         }

         ensureInitialized(player);
      }
   }

   public static int getCurrentAct(Player player) {
      if (player == null) {
         return 0;
      } else {
         int unlocked = getUnlockedAct(player);
         if (unlocked <= 0) {
            return 0;
         } else {
            int stored = player.getPersistentData().getInt("jojo.tusk_current_act");
            return Math.max(1, Math.min(unlocked, stored <= 0 ? 1 : stored));
         }
      }
   }

   public static void setCurrentAct(Player player, int act) {
      if (player != null) {
         int unlocked = getUnlockedAct(player);
         if (unlocked <= 0) {
            player.getPersistentData().putInt("jojo.tusk_current_act", 0);
         } else {
            player.getPersistentData().putInt("jojo.tusk_current_act", Math.max(1, Math.min(unlocked, act)));
         }
      }
   }

   public static int getRightNails(Player player) {
      ensureInitialized(player);
      return player == null ? 0 : Math.max(0, Math.min(5, player.getPersistentData().getInt("jojo.tusk_right_nails")));
   }

   public static void setRightNails(Player player, int value) {
      if (player != null) {
         ensureInitialized(player);
         player.getPersistentData().putInt("jojo.tusk_right_nails", Math.max(0, Math.min(5, value)));
      }
   }

   public static int getLeftNails(Player player) {
      ensureInitialized(player);
      return player == null ? 0 : Math.max(0, Math.min(5, player.getPersistentData().getInt("jojo.tusk_left_nails")));
   }

   public static void setLeftNails(Player player, int value) {
      if (player != null) {
         ensureInitialized(player);
         player.getPersistentData().putInt("jojo.tusk_left_nails", Math.max(0, Math.min(5, value)));
      }
   }

   public static int getTotalNails(Player player) {
      return getRightNails(player) + getLeftNails(player);
   }

   public static boolean isActiveRightArm(Player player) {
      ensureInitialized(player);
      return player != null && player.getPersistentData().getBoolean("jojo.tusk_active_right_arm");
   }

   public static void setActiveRightArm(Player player, boolean value) {
      if (player != null) {
         ensureInitialized(player);
         player.getPersistentData().putBoolean("jojo.tusk_active_right_arm", value);
      }
   }

   public static TuskData.FiringArm getActiveFiringArm(Player player) {
      if (player != null && getTotalNails(player) > 0) {
         boolean right = isActiveRightArm(player);
         if (right && getRightNails(player) <= 0) {
            right = false;
            setActiveRightArm(player, false);
         } else if (!right && getLeftNails(player) <= 0) {
            right = true;
            setActiveRightArm(player, true);
         }

         return right && getRightNails(player) > 0 ? TuskData.FiringArm.RIGHT : (getLeftNails(player) > 0 ? TuskData.FiringArm.LEFT : TuskData.FiringArm.NONE);
      } else {
         return TuskData.FiringArm.NONE;
      }
   }

   public static int getNailsForArm(Player player, TuskData.FiringArm arm) {
      return switch (arm) {
         case RIGHT -> getRightNails(player);
         case LEFT -> getLeftNails(player);
         default -> 0;
      };
   }

   public static boolean consumeNailFromArm(Player player, TuskData.FiringArm arm) {
      if (player == null || arm == null || arm == TuskData.FiringArm.NONE) {
         return false;
      } else if (arm == TuskData.FiringArm.RIGHT) {
         int nails = getRightNails(player);
         if (nails <= 0) {
            return false;
         } else {
            setRightNails(player, nails - 1);
            if (nails == 1 && getLeftNails(player) > 0) {
               setActiveRightArm(player, false);
            }

            return true;
         }
      } else {
         int nails = getLeftNails(player);
         if (nails <= 0) {
            return false;
         } else {
            setLeftNails(player, nails - 1);
            if (nails == 1 && getRightNails(player) > 0) {
               setActiveRightArm(player, true);
            }

            return true;
         }
      }
   }

   public static TuskData.FiringArm consumeNail(Player player) {
      if (player != null && getTotalNails(player) > 0) {
         boolean right = isActiveRightArm(player);
         if (right && getRightNails(player) <= 0) {
            right = false;
            setActiveRightArm(player, false);
         } else if (!right && getLeftNails(player) <= 0) {
            right = true;
            setActiveRightArm(player, true);
         }

         TuskData.FiringArm fired;
         if (right && getRightNails(player) > 0) {
            setRightNails(player, getRightNails(player) - 1);
            fired = TuskData.FiringArm.RIGHT;
            if (getRightNails(player) == 0 && getLeftNails(player) > 0) {
               setActiveRightArm(player, false);
            }
         } else if (getLeftNails(player) > 0) {
            setLeftNails(player, getLeftNails(player) - 1);
            fired = TuskData.FiringArm.LEFT;
            if (getLeftNails(player) == 0 && getRightNails(player) > 0) {
               setActiveRightArm(player, true);
            }
         } else {
            fired = TuskData.FiringArm.NONE;
         }

         return fired;
      } else {
         return TuskData.FiringArm.NONE;
      }
   }

   public static int addNails(Player player, int amount) {
      if (player != null && amount > 0) {
         ensureInitialized(player);
         boolean rightFirst = isActiveRightArm(player);
         int remaining = fillArm(player, rightFirst, amount);
         remaining = fillArm(player, !rightFirst, remaining);
         return amount - remaining;
      } else {
         return 0;
      }
   }

   private static int fillArm(Player player, boolean rightArm, int amount) {
      if (amount <= 0) {
         return 0;
      } else {
         int current = rightArm ? getRightNails(player) : getLeftNails(player);
         int added = Math.min(amount, 5 - current);
         if (rightArm) {
            setRightNails(player, current + added);
         } else {
            setLeftNails(player, current + added);
         }

         return amount - added;
      }
   }

   public static void restoreAllNails(Player player) {
      if (player != null) {
         setRightNails(player, 5);
         setLeftNails(player, 5);
         setActiveRightArm(player, true);
      }
   }

   public static void clearAll(Player player) {
      if (player != null) {
         CompoundTag tag = player.getPersistentData();
         tag.remove("jojo.tusk_unlocked_act");
         tag.remove("jojo.tusk_current_act");
         tag.remove("jojo.tusk_right_nails");
         tag.remove("jojo.tusk_left_nails");
         tag.remove("jojo.tusk_active_right_arm");
         tag.remove("jojo.tusk_initialized");
      }
   }

   private static void ensureInitialized(Player player) {
      if (player != null) {
         CompoundTag tag = player.getPersistentData();
         if (!tag.getBoolean("jojo.tusk_initialized")) {
            tag.putBoolean("jojo.tusk_initialized", true);
            tag.putInt("jojo.tusk_right_nails", 5);
            tag.putInt("jojo.tusk_left_nails", 5);
            tag.putBoolean("jojo.tusk_active_right_arm", true);
         }
      }
   }

   public static void copyPersistentStateAfterClone(Player oldPlayer, Player newPlayer) {
      if (oldPlayer != null && newPlayer != null) {
         CompoundTag oldTag = oldPlayer.getPersistentData();
         CompoundTag newTag = newPlayer.getPersistentData();
         newTag.putInt("jojo.tusk_unlocked_act", oldTag.getInt("jojo.tusk_unlocked_act"));
         newTag.putInt("jojo.tusk_current_act", oldTag.getInt("jojo.tusk_current_act"));
         newTag.putBoolean("jojo.tusk_initialized", oldTag.getBoolean("jojo.tusk_initialized"));
         newTag.putInt("jojo.tusk_right_nails", oldTag.getInt("jojo.tusk_right_nails"));
         newTag.putInt("jojo.tusk_left_nails", oldTag.getInt("jojo.tusk_left_nails"));
         newTag.putBoolean("jojo.tusk_active_right_arm", oldTag.getBoolean("jojo.tusk_active_right_arm"));
      }
   }

   public static enum FiringArm {
      NONE,
      RIGHT,
      LEFT;
   }
}
