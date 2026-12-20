package com.jojo.mod.quest;

import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server-side persistent quest state store for data-driven companion quests (Yefri, Fuko, Silas).
 * States live in the player's persistent quest CompoundTag so death/respawn preserves them,
 * and every update executes silently without leaking system banners into DialogueScreen.
 */
public final class CompanionQuestStateManager {
   private static final String SUBTAG_DIALOGUE_QUESTS = "dialogue_quests";
   private static final String KEY_STATE = "state";
   private static final String KEY_STEP = "step";

   public enum QuestState {
      NOT_STARTED,
      ACTIVE,
      COMPLETED;

      public static QuestState byName(@Nullable String raw) {
         if (raw == null || raw.isBlank()) {
            return NOT_STARTED;
         }
         String norm = raw.trim().toUpperCase(Locale.ROOT);
         for (QuestState value : values()) {
            if (value.name().equals(norm)) {
               return value;
            }
         }
         return NOT_STARTED;
      }
   }

   private CompanionQuestStateManager() {
   }

   public static QuestState getState(@Nullable ServerPlayer player, @Nullable String questId) {
      if (player == null || questId == null || questId.isBlank()) {
         return QuestState.NOT_STARTED;
      }
      CompoundTag quests = getDialogueQuestsTag(player, false);
      if (quests == null || !quests.contains(questId, 10)) {
         return QuestState.NOT_STARTED;
      }
      return QuestState.byName(quests.getCompound(questId).getString(KEY_STATE));
   }

   public static int getStep(@Nullable ServerPlayer player, @Nullable String questId) {
      if (player == null || questId == null || questId.isBlank()) {
         return 0;
      }
      CompoundTag quests = getDialogueQuestsTag(player, false);
      if (quests == null || !quests.contains(questId, 10)) {
         return 0;
      }
      return quests.getCompound(questId).getInt(KEY_STEP);
   }

   public static boolean isState(@Nullable ServerPlayer player, @Nullable String questId, @Nullable QuestState expected) {
      return expected != null && getState(player, questId) == expected;
   }

   public static boolean isStepAtLeast(@Nullable ServerPlayer player, @Nullable String questId, int minStep) {
      return getStep(player, questId) >= minStep;
   }

   public static boolean startQuest(@Nullable ServerPlayer player, @Nullable String questId) {
      if (player == null || questId == null || questId.isBlank()) {
         return false;
      }
      CompoundTag entry = getOrCreateQuestEntry(player, questId);
      QuestState current = QuestState.byName(entry.getString(KEY_STATE));
      if (current != QuestState.NOT_STARTED) {
         return false;
      }
      entry.putString(KEY_STATE, QuestState.ACTIVE.name());
      if (entry.getInt(KEY_STEP) < 1) {
         entry.putInt(KEY_STEP, 1);
      }
      return true;
   }

   public static boolean advanceQuest(@Nullable ServerPlayer player, @Nullable String questId, int targetStep) {
      if (player == null || questId == null || questId.isBlank()) {
         return false;
      }
      CompoundTag entry = getOrCreateQuestEntry(player, questId);
      QuestState current = QuestState.byName(entry.getString(KEY_STATE));
      if (current == QuestState.COMPLETED) {
         return false;
      }
      if (current == QuestState.NOT_STARTED) {
         entry.putString(KEY_STATE, QuestState.ACTIVE.name());
      }
      int nextStep = targetStep > 0 ? targetStep : entry.getInt(KEY_STEP) + 1;
      entry.putInt(KEY_STEP, nextStep);
      return true;
   }

   public static boolean completeQuest(@Nullable ServerPlayer player, @Nullable String questId) {
      if (player == null || questId == null || questId.isBlank()) {
         return false;
      }
      CompoundTag entry = getOrCreateQuestEntry(player, questId);
      QuestState current = QuestState.byName(entry.getString(KEY_STATE));
      if (current == QuestState.COMPLETED) {
         return false;
      }
      entry.putString(KEY_STATE, QuestState.COMPLETED.name());
      if (entry.getInt(KEY_STEP) < 1) {
         entry.putInt(KEY_STEP, 1);
      }
      return true;
   }

   private static CompoundTag getOrCreateQuestEntry(ServerPlayer player, String questId) {
      CompoundTag root = getDialogueQuestsTag(player, true);
      if (!root.contains(questId, 10)) {
         root.put(questId, new CompoundTag());
      }
      return root.getCompound(questId);
   }

   @Nullable
   private static CompoundTag getDialogueQuestsTag(ServerPlayer player, boolean create) {
      CompoundTag questRoot = NpcQuestManager.getQuestData(player);
      if (!questRoot.contains(SUBTAG_DIALOGUE_QUESTS, 10)) {
         if (!create) {
            return null;
         }
         questRoot.put(SUBTAG_DIALOGUE_QUESTS, new CompoundTag());
      }
      return questRoot.getCompound(SUBTAG_DIALOGUE_QUESTS);
   }
}
