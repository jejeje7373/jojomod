package com.blockclover.client.quest;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.FarmSites.Row;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.people.StoryHooks;
import com.blockclover.worldgen.HageWorld;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

record FieldLessonUi(String task, int step, boolean working, boolean grimoire, String destination) {
   static final String STEP = "blockclover.prelude.q.jun_grow.s3";
   private static final String PREFIX = "blockclover.prelude.q.jun_grow.field.";

   @Nullable
   static FieldLessonUi current(String textKey, @Nullable LocalPlayer player) {
      if ("blockclover.prelude.q.jun_grow.s3".equals(textKey) && player != null) {
         FarmMotionPayload motion = ClientFarming.motion(player.getId());
         boolean active = motion != null && "f_se1".equals(motion.site()) && FarmCatalog.tasks().containsKey(motion.task());
         FarmStatePayload basket = ClientFarming.state();
         int step = active ? motion.step() : 0;
         String task = active ? motion.task() : FarmCatalog.task(FarmCatalog.rotation(basket == null ? 0 : basket.visits()), step);
         boolean working = active && motion.startTick() >= 0L;
         QuestWaypointPayload waypoint = QuestClientModel.waypoint();
         QuestView.TrackerView tracker = QuestClientModel.view().tracker();
         String destination = "blockclover.prelude.place.farmstead";
         if (tracker != null
            && "blockclover.prelude.q.jun_grow.s3".equals(tracker.text())
            && waypoint.shown()
            && waypoint.placeName().startsWith("blockclover.prelude.row.")) {
            destination = waypoint.placeName();
         } else if (player.level().dimension() == HageWorld.LEVEL) {
            Row row = FarmSites.visitRow("f_se1", player.position(), motion);
            if (row != null) {
               destination = row.questName();
            }
         }

         return new FieldLessonUi(task, step, working, StoryHooks.farmGrimoire(player), destination);
      } else {
         return null;
      }
   }

   String instruction() {
      String line = QuestHud.template("blockclover.prelude.q.jun_grow.field." + (this.working ? "working." : "") + this.task);
      return this.task.equals("harvest") ? line : QuestHud.template("blockclover.prelude.q.jun_grow.field." + (this.step == 0 ? "first" : "second"), line);
   }

   String hint() {
      return QuestHud.template("blockclover.prelude.q.jun_grow.field." + (this.grimoire ? "hint" : "book"));
   }
}
