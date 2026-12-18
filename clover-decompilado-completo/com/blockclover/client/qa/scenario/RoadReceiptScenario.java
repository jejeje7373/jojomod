package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.quest.RoadTrinketScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.quest.QuestView;
import com.blockclover.registry.CloverAttachments;
import java.util.List;

public final class RoadReceiptScenario implements ClientQaScenario {
   private RoadTrinkets.Collection previous;
   private String item;
   private QuestView previousJournal;

   @Override
   public String description() {
      return "Road quest trinket receipts and equipment navigation";
   }

   @Override
   public long timeoutSeconds() {
      return 155L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.InGame> world = ClientAudit.InGame.class;
      s.action("empty_test_collection", world, 0.5F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.previous = RoadTrinkets.of(p);
         p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
         return null;
      }));

      for (String source : List.of("washout", "west_portal", "temple")) {
         s.action("award_" + source, world, 0.25F, (mc, audit) -> this.item = HageQa.onServer(mc, p -> {
            String awarded = RoadTrinkets.grant(p, source);
            HageQa.result(audit, source + "_once", !awarded.isEmpty() && RoadTrinkets.grant(p, source).isEmpty(), awarded);
            return awarded;
         }));
         s.waitFor(
            source + "_received",
            ClientAudit.AnyScreen.class,
            0.0F,
            16.0F,
            mc -> mc.gui.screen() instanceof RoadTrinketScreen card
               && card.pieceId().equals(this.item)
               && !card.effect().contains("Format error")
               && this.item.equals(RoadTrinkets.of(mc.player).receipts().get(source))
         );
         s.capture(source + "_received", RoadTrinketScreen.class, 0.6F);
         s.key(source + "_view_equipment", RoadTrinketScreen.class, 0.8F, 257);
         s.check(
            source + "_focused",
            CloverStatSheetScreen.class,
            0.3F,
            mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet
               && sheet.tab().equals("equipment")
               && this.item.equals(sheet.selectedEquipment())
               && RoadTrinkets.of(mc.player).worn().isEmpty()
         );
         s.capture(source + "_equipment", CloverStatSheetScreen.class, 0.5F);
         s.key(source + "_return", CloverStatSheetScreen.class, 0.7F, 256);
      }

      s.action(
         "open_completed_quest",
         world,
         0.25F,
         (mc, audit) -> {
            this.previousJournal = QuestClientModel.view();
            QuestUiQa.hold(true);
            QuestView.Entry entry = new QuestView.Entry(
               "journey/muster_temple", "main", "blockclover.road.q.muster_temple.title", "", null, null, null, "done", 13, List.of(), QuestView.Rewards.NONE
            );
            QuestUiQa.view(new QuestView(true, null, null, false, null, List.of(entry), "", 0, 1, "morning", "", null, List.of(), false, List.of()));
            mc.gui.setScreen(new QuestJournalScreen());
         }
      );
      s.key("replay_saved_award", QuestJournalScreen.class, 0.35F, 257);
      s.check("journal_displays_same_earned_piece", RoadTrinketScreen.class, 0.3F, mc -> ((RoadTrinketScreen)mc.gui.screen()).pieceId().equals(this.item));
      s.key("dismiss_replay", RoadTrinketScreen.class, 0.4F, 256);
      s.key("return_to_world", QuestJournalScreen.class, 0.35F, 256);
      s.action("restore_journal", world, 0.25F, (mc, audit) -> {
         QuestUiQa.view(this.previousJournal);
         QuestUiQa.hold(false);
      });
      s.action("restore_collection", world, 0.5F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.ROAD_TRINKETS, this.previous);
         return null;
      }));
   }
}
