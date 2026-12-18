package com.blockclover.quest;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.level.ServerPlayer;

public final class QuestEvents {
   private static final List<QuestEvents.CutscenePoint> CUTSCENES = new CopyOnWriteArrayList<>();
   private static final List<QuestEvents.StateChanged> CHANGES = new CopyOnWriteArrayList<>();
   private static final List<QuestEvents.DialogueEnd> DIALOGUE_ENDS = new CopyOnWriteArrayList<>();

   private QuestEvents() {
   }

   public static void onCutscenePoint(QuestEvents.CutscenePoint listener) {
      CUTSCENES.add(listener);
   }

   public static void onChanged(QuestEvents.StateChanged listener) {
      CHANGES.add(listener);
   }

   public static void onDialogueEnd(QuestEvents.DialogueEnd listener) {
      DIALOGUE_ENDS.add(listener);
   }

   public static void cutscenePoint(ServerPlayer player, String id) {
      CUTSCENES.forEach(listener -> listener.reached(player, id));
   }

   static void changed(ServerPlayer player, QuestState state) {
      CHANGES.forEach(listener -> listener.changed(player, state));
   }

   static void dialogueEnded(ServerPlayer player, String npc, QuestDialogueEndPayload.Reason reason) {
      DIALOGUE_ENDS.forEach(listener -> listener.ended(player, npc, reason));
   }

   @FunctionalInterface
   public interface CutscenePoint {
      void reached(ServerPlayer var1, String var2);
   }

   @FunctionalInterface
   public interface DialogueEnd {
      void ended(ServerPlayer var1, String var2, QuestDialogueEndPayload.Reason var3);
   }

   @FunctionalInterface
   public interface StateChanged {
      void changed(ServerPlayer var1, QuestState var2);
   }
}
