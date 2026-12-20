package com.blockclover.client.quest;

import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class QuestUiQa {
   private QuestUiQa() {
   }

   public static void hold(boolean on) {
      QuestClientModel.qaHold = on;
   }

   public static void view(QuestView view) {
      QuestClientModel.setView(view);
   }

   public static void waypoint(QuestWaypointPayload waypoint) {
      QuestClientModel.setWaypoint(waypoint);
   }

   public static boolean showsTrainingLead() {
      QuestView view = QuestClientModel.view();
      QuestView.TrackerView tracker = view.tracker();
      QuestWaypointPayload pin = QuestClientModel.waypoint();
      if (!view.guidedTraining() || view.mainRest() != null || view.journalWait() != null || tracker == null) {
         return false;
      } else {
         return view.waiting().isEmpty()
            ? tracker.quest() == null && !pin.shown()
            : pin.shown()
               && view.waiting()
                  .stream()
                  .anyMatch(lead -> lead.id().equals(tracker.quest()) && (lead.npc() == null || lead.npc().equals("blockclover.prelude.npc." + pin.npc())));
      }
   }

   public static void dialogue(QuestDialoguePayload box) {
      QuestClientModel.setDialogue(box);
   }

   public static void endDialogue() {
      QuestClientModel.endDialogue(QuestDialogueEndPayload.Reason.CLOSED);
   }

   public static void notices(List<QuestState.Notice> notices) {
      QuestClientModel.addNotices(notices);
   }

   public static void skipReveal() {
      QuestHud.skipReveal();
   }

   public static boolean talking() {
      return QuestHud.talking();
   }

   public static boolean cursorFree() {
      return QuestHud.cursorFree();
   }

   public static int selected() {
      return QuestHud.selected();
   }

   public static boolean answered() {
      return QuestHud.answered();
   }

   public static double[] replyPoint(int reply) {
      return QuestHud.replyPoint(reply);
   }

   public static boolean guideShown() {
      return QuestHud.guideShown();
   }

   public static String trackerWhere() {
      return QuestHud.trackerWhere();
   }

   @Nullable
   public static Vec3 fieldGuidePoint() {
      return QuestHud.paintedFieldPoint();
   }

   public static int kitchenWaypointOffset() {
      return QuestHud.kitchenWaypointOffset;
   }

   public static boolean portraitShown() {
      return QuestHud.portraitShown();
   }

   public static int drawnDialogueTop(int token) {
      return QuestHud.drawnDialogueTop(token);
   }

   public static boolean trackerShown() {
      return QuestHud.trackerShown();
   }

   public static List<String> trackerCounterLines() {
      return QuestHud.trackerCounterLines();
   }

   public static List<String> trackerWaitLines() {
      return QuestHud.trackerWaitLines();
   }

   public static List<String> trackerLines() {
      return QuestHud.trackerLines();
   }

   public static List<String> trackerObjectiveKeys() {
      return QuestHud.trackerObjectiveKeys();
   }

   public static String drillHintShown() {
      return QuestHud.drillHintShown();
   }

   public static String drillHintState() {
      return QuestHud.drillHintState();
   }

   public static void probe(boolean on) {
      QuestHud.probe = on;
   }

   @Nullable
   public static int[] drawnMark(int entityId) {
      return QuestHud.DRAWN_MARKS.get(entityId);
   }

   @Nullable
   public static int[] drawnGuide() {
      return QuestHud.drawnGuide;
   }

   public static int toastsShown() {
      return QuestHud.toastsShown();
   }

   public static int toastsQueued() {
      return QuestHud.toastsQueued();
   }

   public static List<String> keepsakesReceived() {
      return QuestHud.keepsakesReceived();
   }
}
