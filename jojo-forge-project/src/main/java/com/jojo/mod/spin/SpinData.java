package com.jojo.mod.spin;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public final class SpinData {
   private static final String PREFIX = "jojo.spin_";
   private static final String KEY_USER = "jojo.spin_user";
   private static final String KEY_BOOK_STARTED = "jojo.spin_book_started";
   private static final String KEY_COMPLETED_LESSONS = "jojo.spin_completed_lessons";
   private static final String KEY_CORPSE_LEFT_ARM_BOUND = "jojo.corpse_left_arm_bound";
   private static final String KEY_COMPANION_HORSE = "jojo.spin_companion_horse";
   private static final String KEY_COMPANION_SADDLE_GRANTED = "jojo.spin_companion_saddle_granted";
   private static final String KEY_SUNFLOWER_OBSERVED = "jojo.spin_sunflower_observed";
   private static final String KEY_NAUTILUS_OBSERVED = "jojo.spin_nautilus_observed";
   private static final String KEY_LESSON_FIVE_READ = "jojo.spin_lesson_five_read";
   private static final String KEY_HORSE_STAMINA = "jojo.spin_horse_stamina";
   private static final String KEY_HORSE_SPIN = "jojo.spin_horse_spin";

   private SpinData() {
   }

   public static boolean isSpinUser(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.spin_user");
   }

   public static void setSpinUser(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.spin_user", value);
      }
   }

   public static boolean hasStartedBook(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.spin_book_started");
   }

   public static void setBookStarted(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.spin_book_started", value);
      }
   }

   public static int getCompletedLessons(Player player) {
      return player == null ? 0 : Math.max(0, Math.min(5, player.getPersistentData().getInt("jojo.spin_completed_lessons")));
   }

   public static void setCompletedLessons(Player player, int value) {
      if (player != null) {
         player.getPersistentData().putInt("jojo.spin_completed_lessons", Math.max(0, Math.min(5, value)));
      }
   }

   public static boolean hasCompletedLesson(Player player, int lesson) {
      return lesson >= 1 && getCompletedLessons(player) >= lesson;
   }

   public static boolean isCorpseLeftArmBound(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.corpse_left_arm_bound");
   }

   public static void setCorpseLeftArmBound(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.corpse_left_arm_bound", value);
      }
   }

   public static boolean isCorpseRightArmAbsorbed(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.corpse_right_arm_absorbed");
   }

   public static void setCorpseRightArmAbsorbed(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.corpse_right_arm_absorbed", value);
      }
   }

   public static boolean hasVisitedDevilsPalm(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.visited_devils_palm");
   }

   public static void setVisitedDevilsPalm(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.visited_devils_palm", value);
      }
   }

   public static Optional<UUID> getCompanionHorseUuid(Player player) {
      if (player == null) {
         return Optional.empty();
      } else {
         return player.getPersistentData().hasUUID("jojo.spin_companion_horse")
            ? Optional.of(player.getPersistentData().getUUID("jojo.spin_companion_horse"))
            : Optional.empty();
      }
   }

   public static void setCompanionHorseUuid(Player player, UUID horseUuid) {
      if (player != null) {
         if (horseUuid == null) {
            player.getPersistentData().remove("jojo.spin_companion_horse");
         } else {
            player.getPersistentData().putUUID("jojo.spin_companion_horse", horseUuid);
         }
      }
   }

   public static boolean wasCompanionSaddleGranted(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.spin_companion_saddle_granted");
   }

   public static void setCompanionSaddleGranted(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.spin_companion_saddle_granted", value);
      }
   }

   public static boolean hasObservedSunflower(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.spin_sunflower_observed");
   }

   public static void setObservedSunflower(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.spin_sunflower_observed", value);
      }
   }

   public static boolean hasObservedNautilus(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.spin_nautilus_observed");
   }

   public static void setObservedNautilus(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.spin_nautilus_observed", value);
      }
   }

   public static boolean hasReadLessonFive(Player player) {
      return player != null && player.getPersistentData().getBoolean("jojo.spin_lesson_five_read");
   }

   public static void setLessonFiveRead(Player player, boolean value) {
      if (player != null) {
         player.getPersistentData().putBoolean("jojo.spin_lesson_five_read", value);
      }
   }

   public static int getHorseStamina(Player player) {
      if (player == null) {
         return 1000;
      } else {
         CompoundTag tag = player.getPersistentData();
         return !tag.contains("jojo.spin_horse_stamina") ? 1000 : Math.max(0, Math.min(1000, tag.getInt("jojo.spin_horse_stamina")));
      }
   }

   public static void setHorseStamina(Player player, int value) {
      if (player != null) {
         player.getPersistentData().putInt("jojo.spin_horse_stamina", Math.max(0, Math.min(1000, value)));
      }
   }

   public static int getSpinGauge(Player player) {
      return player == null ? 0 : Math.max(0, Math.min(1000, player.getPersistentData().getInt("jojo.spin_horse_spin")));
   }

   public static void setSpinGauge(Player player, int value) {
      if (player != null) {
         player.getPersistentData().putInt("jojo.spin_horse_spin", Math.max(0, Math.min(1000, value)));
      }
   }

   @Deprecated
   public static int getHorseSpin(Player player) {
      return getSpinGauge(player);
   }

   @Deprecated
   public static void setHorseSpin(Player player, int value) {
      setSpinGauge(player, value);
   }

   public static boolean hasAnyData(Player player) {
      if (player == null) {
         return false;
      } else {
         CompoundTag tag = player.getPersistentData();
         return tag.contains("jojo.spin_user")
            || tag.contains("jojo.spin_book_started")
            || tag.contains("jojo.spin_completed_lessons")
            || tag.contains("jojo.corpse_left_arm_bound")
            || tag.hasUUID("jojo.spin_companion_horse")
            || tag.contains("jojo.spin_companion_saddle_granted")
            || tag.contains("jojo.spin_sunflower_observed")
            || tag.contains("jojo.spin_nautilus_observed")
            || tag.contains("jojo.spin_lesson_five_read")
            || tag.contains("jojo.spin_horse_stamina")
            || tag.contains("jojo.spin_horse_spin");
      }
   }

   public static void clearAll(Player player) {
      if (player != null) {
         CompoundTag tag = player.getPersistentData();
         tag.remove("jojo.spin_user");
         tag.remove("jojo.spin_book_started");
         tag.remove("jojo.spin_completed_lessons");
         tag.remove("jojo.corpse_left_arm_bound");
         tag.remove("jojo.corpse_right_arm_absorbed");
         tag.remove("jojo.spin_companion_horse");
         tag.remove("jojo.spin_companion_saddle_granted");
         tag.remove("jojo.spin_sunflower_observed");
         tag.remove("jojo.spin_nautilus_observed");
         tag.remove("jojo.spin_lesson_five_read");
         tag.remove("jojo.spin_horse_stamina");
         tag.remove("jojo.spin_horse_spin");
         SpinOwnedHorseRecall.clear(player);
      }
   }

   public static void copyPersistentStateAfterClone(Player oldPlayer, Player newPlayer) {
      if (oldPlayer != null && newPlayer != null) {
         CompoundTag oldTag = oldPlayer.getPersistentData();
         CompoundTag newTag = newPlayer.getPersistentData();
         newTag.putBoolean("jojo.spin_user", oldTag.getBoolean("jojo.spin_user"));
         newTag.putBoolean("jojo.spin_book_started", oldTag.getBoolean("jojo.spin_book_started"));
         newTag.putInt("jojo.spin_completed_lessons", oldTag.getInt("jojo.spin_completed_lessons"));
         newTag.putBoolean("jojo.corpse_left_arm_bound", oldTag.getBoolean("jojo.corpse_left_arm_bound"));
         newTag.putBoolean("jojo.corpse_right_arm_absorbed", oldTag.getBoolean("jojo.corpse_right_arm_absorbed"));
         newTag.putBoolean("jojo.visited_devils_palm", oldTag.getBoolean("jojo.visited_devils_palm"));
         newTag.putBoolean("jojo.dp_first_arrival_done", oldTag.getBoolean("jojo.dp_first_arrival_done"));
         newTag.putBoolean("jojo.dp_first_part_granted", oldTag.getBoolean("jojo.dp_first_part_granted"));
         if (oldTag.contains("jojo.dp_first_palm_id")) {
            newTag.putLong("jojo.dp_first_palm_id", oldTag.getLong("jojo.dp_first_palm_id"));
         }
         if (oldTag.contains("jojo.dp_last_boss_palm_id")) {
            newTag.putLong("jojo.dp_last_boss_palm_id", oldTag.getLong("jojo.dp_last_boss_palm_id"));
         }
         if (oldTag.contains("jojo.dp_last_boss_tick")) {
            newTag.putLong("jojo.dp_last_boss_tick", oldTag.getLong("jojo.dp_last_boss_tick"));
         }
         newTag.putBoolean("jojo.spin_companion_saddle_granted", oldTag.getBoolean("jojo.spin_companion_saddle_granted"));
         newTag.putBoolean("jojo.spin_sunflower_observed", oldTag.getBoolean("jojo.spin_sunflower_observed"));
         newTag.putBoolean("jojo.spin_nautilus_observed", oldTag.getBoolean("jojo.spin_nautilus_observed"));
         newTag.putBoolean("jojo.spin_lesson_five_read", oldTag.getBoolean("jojo.spin_lesson_five_read"));
         newTag.putInt("jojo.spin_horse_stamina", oldTag.contains("jojo.spin_horse_stamina") ? oldTag.getInt("jojo.spin_horse_stamina") : 1000);
         newTag.putInt("jojo.spin_horse_spin", oldTag.getInt("jojo.spin_horse_spin"));
         if (oldTag.hasUUID("jojo.spin_companion_horse")) {
            newTag.putUUID("jojo.spin_companion_horse", oldTag.getUUID("jojo.spin_companion_horse"));
         }
      }
   }
}
