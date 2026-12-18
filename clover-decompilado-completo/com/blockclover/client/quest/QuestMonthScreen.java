package com.blockclover.client.quest;

import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.quest.QuestView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class QuestMonthScreen extends Screen {
   private static final CloverUiTexture CARD = new CloverUiTexture("quest_month");
   private static final double COUNT_SECONDS = 1.0;
   private static final long GUARD_MILLIS = 400L;
   private final CloverTexelSurface card = new CloverTexelSurface(524, 304);
   private final QuestView.MontageView montage;
   private final long opened = Util.getMillis();
   @Nullable
   private QuestBookPaint.Month painted;

   public QuestMonthScreen(QuestView.MontageView montage) {
      super(Component.translatable(montage.month()));
      this.montage = montage;
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      double k = QuestHud.reducedMotion() ? 1.0 : Math.min(1.0, Math.floor((Util.getMillis() - this.opened) / 125.0) * 0.125 / 1.0);
      k = 1.0 - (1.0 - k) * (1.0 - k);
      QuestBookPaint.Month m = new QuestBookPaint.Month(
         QuestHud.tr(this.montage.month()),
         QuestHud.tr(this.montage.card()),
         Math.round(this.montage.xp() * k),
         (int)Math.round(this.montage.levels() * k),
         (int)Math.round(this.montage.points() * k),
         (int)Math.round(this.montage.days() * k),
         this.montage.pages().isEmpty() ? "" : QuestHud.say("reward.page", QuestHud.pages(this.montage.pages())),
         this.montage.last(),
         "ENTER"
      );
      if (!m.equals(this.painted) || CARD.id() == null) {
         QuestBookPaint.month(this.card, m, QuestHud::say);
         CARD.upload(this.card);
         this.painted = m;
      }

      g.fill(0, 0, this.width, this.height, -1710552825);
      CloverTexelFrame f = QuestHud.frame();
      f.push(g.pose(), f.centreX(520), f.centreY(300));
      CARD.draw(g, 0, 0);
      g.pose().popMatrix();
   }

   private boolean dismiss() {
      if (Util.getMillis() - this.opened >= 400L) {
         this.onClose();
      }

      return true;
   }

   public void onClose() {
      QuestHud.monthSeen(this.montage);
      super.onClose();
   }

   public boolean keyPressed(KeyEvent event) {
      return this.dismiss();
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      return this.dismiss();
   }
}
