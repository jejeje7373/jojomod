package com.blockclover.client.quest;

import com.blockclover.quest.QuestActionPayload;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestReplyPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestSyncPayload;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

public final class QuestClientModel {
   private static final List<QuestClientModel.Listener> LISTENERS = new ArrayList<>();
   private static QuestView view = QuestView.EMPTY;
   private static int solarSample;
   private static long sampleTick;
   private static boolean sampleStarted;
   private static QuestWaypointPayload waypoint = QuestWaypointPayload.NONE;
   @Nullable
   private static QuestDialoguePayload dialogue;
   static boolean qaHold;

   private QuestClientModel() {
   }

   public static void listen(QuestClientModel.Listener listener) {
      LISTENERS.add(listener);
   }

   public static void unlisten(QuestClientModel.Listener listener) {
      LISTENERS.remove(listener);
   }

   public static QuestView view() {
      return view;
   }

   public static QuestWaypointPayload waypoint() {
      return waypoint;
   }

   @Nullable
   public static QuestDialoguePayload dialogue() {
      return dialogue;
   }

   public static void reply(int index) {
      if (dialogue != null) {
         ClientPacketDistributor.sendToServer(new QuestReplyPayload(dialogue.token(), index), new CustomPacketPayload[0]);
      }
   }

   public static void closeDialogue() {
      send(0, "");
   }

   public static void track(String quest) {
      send(1, quest);
   }

   public static void untrack() {
      send(2, "");
   }

   public static void abandon(String quest) {
      send(5, quest);
   }

   public static void journalOpened() {
      send(3, "");
   }

   public static void montageSeen() {
      send(4, "");
   }

   private static void send(int action, String quest) {
      ClientPacketDistributor.sendToServer(new QuestActionPayload(action, quest), new CustomPacketPayload[0]);
   }

   static void sync(QuestSyncPayload update) {
      solarSample = update.timeOfDay();
      LocalPlayer player = Minecraft.getInstance().player;
      sampleStarted = player != null;
      if (player != null) {
         sampleTick = player.level().getGameTime();
      }

      setView(update.view());
   }

   public static long storyTimeOfDay(LocalPlayer player) {
      if (!sampleStarted) {
         sampleTick = player.level().getGameTime();
         sampleStarted = true;
      }

      return solarSample + Math.max(0L, player.level().getGameTime() - sampleTick);
   }

   static void setView(QuestView next) {
      QuestView before = view;
      view = next;
      LISTENERS.forEach(l -> l.viewChanged(before, next));
   }

   static void setWaypoint(QuestWaypointPayload next) {
      waypoint = next;
      LISTENERS.forEach(l -> l.waypointChanged(next));
   }

   static void setDialogue(QuestDialoguePayload box) {
      dialogue = box;
      LISTENERS.forEach(l -> l.dialogue(box));
   }

   static void endDialogue(QuestDialogueEndPayload.Reason reason) {
      dialogue = null;
      LISTENERS.forEach(l -> l.dialogueEnded(reason));
   }

   static void addNotices(List<QuestState.Notice> notices) {
      notices.forEach(n -> LISTENERS.forEach(l -> l.notice(n)));
   }

   static void clear() {
      if (dialogue != null) {
         endDialogue(QuestDialogueEndPayload.Reason.CLOSED);
      }

      view = QuestView.EMPTY;
      solarSample = 0;
      sampleStarted = false;
      waypoint = QuestWaypointPayload.NONE;
      LISTENERS.forEach(QuestClientModel.Listener::cleared);
   }

   public interface Listener {
      default void viewChanged(QuestView before, QuestView now) {
      }

      default void waypointChanged(QuestWaypointPayload now) {
      }

      default void dialogue(QuestDialoguePayload box) {
      }

      default void dialogueEnded(QuestDialogueEndPayload.Reason reason) {
      }

      default void notice(QuestState.Notice notice) {
      }

      default void cleared() {
      }
   }
}
