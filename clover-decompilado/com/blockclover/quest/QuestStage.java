package com.blockclover.quest;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import org.jspecify.annotations.Nullable;

public final class QuestStage {
   private QuestStage() {
   }

   public static boolean pageUnlocked(ServerPlayer player, String moveId) {
      return player.isCreative() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) || pageUnlocked(QuestLoader.data(), moveId);
   }

   static boolean pageUnlocked(@Nullable QuestData data, String moveId) {
      return data == null || data.lockedMove(moveId) == null;
   }

   public static int chapter(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      return state != null && state.chapterDone ? 1 : 0;
   }
}
