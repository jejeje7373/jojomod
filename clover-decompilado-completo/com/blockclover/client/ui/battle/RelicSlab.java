package com.blockclover.client.ui.battle;

import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.client.relic.RelicView;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.relic.RelicSwitch;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.HumanoidArm;
import org.jspecify.annotations.Nullable;

final class RelicSlab {
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("hud_relic_slots");
   private static final StatSheetPaint.Pal P = new StatSheetPaint.Pal(CloverUiThemes.grimoire());
   private static final long STEP_NS = 125000000L;
   @Nullable
   private static RelicSlotsRules.Slots painted;
   private static int paintedStrap = -1;
   private static double lastTome;
   private static double lastScroll;
   private static long tomeReadyAt = Long.MIN_VALUE;
   private static long scrollReadyAt = Long.MIN_VALUE;

   private RelicSlab() {
   }

   static void draw(GuiGraphicsExtractor g, Minecraft mc, CloverTexelFrame f, double alpha) {
      if (mc.player != null && !(alpha <= 0.0) && RelicSwitch.onHere()) {
         RelicView view = RelicView.current(RelicClientState.castingSlotKey(), ClientControlLock.locked());
         if (view.any()) {
            long now = System.nanoTime();
            if (lastTome > 0.0 && view.tomeLeft() <= 0.0) {
               tomeReadyAt = now;
            }

            if (lastScroll > 0.0 && view.scrollLeft() <= 0.0) {
               scrollReadyAt = now;
            }

            lastTome = view.tomeLeft();
            lastScroll = view.scrollLeft();
            boolean indicatorLeft = mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR && mc.player.getMainArm() == HumanoidArm.LEFT;
            RelicSlotsRules.Place at = RelicSlotsRules.place(f.cols(), f.rows(), f.guiScale(), f.t(), indicatorLeft);
            RelicSlotsRules.Slots m = RelicSlotsRules.slots(
               view,
               (int)(now / 125000000L & 2147483647L),
               since(tomeReadyAt, now),
               since(scrollReadyAt, now),
               RelicKeys.TOME.getTranslatedKeyMessage().getString(),
               RelicKeys.SCROLL.getTranslatedKeyMessage().getString()
            );
            if (m != null) {
               int strap = Math.max(0, at.strap());
               if (!m.equals(painted) || strap != paintedStrap || TEXTURE.id() == null) {
                  CloverTexelSurface s = new CloverTexelSurface(64 + strap, 55);
                  RelicSlotsPaint.paint(s, m, strap, P);
                  TEXTURE.upload(s);
                  painted = m;
                  paintedStrap = strap;
               }

               f.push(g.pose(), at.x() * f.t(), at.y() * f.t());
               TEXTURE.draw(g, 0, 0, 0, 0, 64 + strap, 55, alpha < 1.0 ? (int)Math.round(alpha * 255.0) << 24 | 16777215 : -1);
               g.pose().popMatrix();
            }
         }
      }
   }

   @Nullable
   private static Integer since(long readyAt, long now) {
      if (readyAt == Long.MIN_VALUE) {
         return null;
      } else {
         long steps = (now - readyAt) / 125000000L;
         return steps < 4L ? (int)steps : null;
      }
   }
}
