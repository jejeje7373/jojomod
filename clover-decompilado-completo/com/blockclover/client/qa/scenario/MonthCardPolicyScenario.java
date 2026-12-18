package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.quest.QuestView;
import java.util.List;

public final class MonthCardPolicyScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private QuestView before;

   @Override
   public String description() {
      return "An incidental month card over world-only steps is put away; the steps still run";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action(
         "card_arrives_early",
         GAME,
         0.2F,
         (mc, log) -> {
            this.before = QuestClientModel.view();
            QuestUiQa.view(
               QuestUiScenario.view(
                  new QuestView.MontageView("blockclover.prelude.month.july", "blockclover.prelude.montage.july", 1840L, 2, 8, 9, 46, List.of(), false)
               )
            );
         }
      );
      s.waitFor("card_opened_over_the_world", ClientAudit.AnyScreen.class, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof QuestMonthScreen);
      s.command("world_step_after_card", GAME, 0.0F, "time set noon");
      s.check("card_put_away_once", GAME, 0.5F, mc -> mc.gui.screen() == null);
      s.action("restore_view", GAME, 0.0F, (mc, log) -> QuestUiQa.view(this.before));
      s.check("card_stays_away", GAME, 1.0F, mc -> mc.gui.screen() == null);
      s.done(GAME, 0.2F);
   }
}
