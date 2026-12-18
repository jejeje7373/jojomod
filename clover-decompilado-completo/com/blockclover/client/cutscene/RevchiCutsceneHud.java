package com.blockclover.client.cutscene;

import com.blockclover.BlockClover;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.hud.CloverHudCrossfade;
import com.blockclover.client.ui.hud.CloverHudFade;
import com.blockclover.client.ui.hud.CloverHudProbe;
import com.blockclover.cutscene.RevchiCutsceneData;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

final class RevchiCutsceneHud {
   private static final Resource TEXT = new Resource(BlockClover.id("farming/text"));
   private static final Resource HEAD = new Resource(BlockClover.id("farming/micro"));
   private static final CloverHudCrossfade<RevchiCutsceneData.Caption> CAPTION = new CloverHudCrossfade<>();
   private static final CloverHudFade SKIP = new CloverHudFade();

   private RevchiCutsceneHud() {
   }

   static void draw(GuiGraphicsExtractor g, DeltaTracker dt) {
      RevchiCutsceneData.CameraFrame frame = ClientRevchiCutscene.active() ? ClientRevchiCutscene.currentFrame() : null;
      if (frame == null) {
         CAPTION.cut();
         SKIP.cut();
      } else {
         long ms = Util.getMillis();
         CAPTION.step(frame.caption(), ms);
         SKIP.step(ClientRevchiCutscene.skippable(), ms);
         CloverTexelFrame f = QuestHud.frame();
         f.push(g.pose(), 0, 0);
         if (CAPTION.leaving() != null) {
            caption(g, f, "revchi.caption_out", CAPTION.leaving(), CAPTION.leavingAlpha());
         }

         if (CAPTION.shown() != null) {
            caption(g, f, "revchi.caption", CAPTION.shown(), CAPTION.alpha());
         }

         if (SKIP.visible()) {
            Font font = Minecraft.getInstance().font;
            Component skip = Component.translatable("cutscene.blockclover.revchi.skip").withStyle(s -> s.withFont(HEAD));
            int sw = font.width(skip) + 16;
            int sx = f.cols() - sw - 10;
            int sy = 10 + SKIP.rise(QuestHud.reducedMotion());
            ribbon(g, sx, sy, sw, 15, SKIP.alpha());
            g.text(font, skip, sx + 8, sy + 4, CloverHudFade.tint(-2634574, SKIP.alpha()), false);
            CloverHudProbe.drawn("revchi.skip", f, g.pose(), sx, sy, sw, 15, SKIP.alpha());
         }

         g.pose().popMatrix();
         if (frame.veil() > 0.001) {
            int alpha = Math.clamp((long)Math.round((float)(255.0 * frame.veil())), 0, 255);
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), alpha << 24);
         }
      }
   }

   private static void caption(GuiGraphicsExtractor g, CloverTexelFrame f, String piece, RevchiCutsceneData.Caption caption, double alpha) {
      Font font = Minecraft.getInstance().font;
      Component who = Component.translatable(caption.speakerKey()).withStyle(s -> s.withFont(HEAD));
      Component text = Component.translatable(caption.key()).withStyle(s -> s.withFont(TEXT));
      int cols = f.cols();
      int w = Math.max(1, Math.min(cols - 32, Math.min(390, Math.max(font.width(who), font.width(text)) + 26)));
      List<FormattedCharSequence> lines = font.split(text, Math.max(1, w - 20));
      int h = 19 + 10 * lines.size();
      int x = (cols - w) / 2;
      int y = f.rows() - h - 14;
      ribbon(g, x, y, w, h, alpha);
      g.text(font, who, (cols - font.width(who)) / 2, y + 4, CloverHudFade.tint(-1586551, alpha), false);

      for (int i = 0; i < lines.size(); i++) {
         FormattedCharSequence row = lines.get(i);
         g.text(font, row, (cols - font.width(row)) / 2, y + 15 + i * 10, CloverHudFade.tint(-3372, alpha), false);
      }

      CloverHudProbe.drawn(piece, f, g.pose(), x, y, w, h, alpha);
   }

   private static void ribbon(GuiGraphicsExtractor g, int x, int y, int width, int height, double alpha) {
      int wing = Math.min(20, width / 4);
      g.fill(x + wing, y, x + width - wing, y + height, CloverHudFade.tint(-1273950446, alpha));
      g.fill(x + wing, y, x + width - wing, y + 1, CloverHudFade.tint(1726136954, alpha));
      g.fill(x + wing, y + height - 1, x + width - wing, y + height, CloverHudFade.tint(1155711610, alpha));

      for (int i = 0; i < wing; i++) {
         float frac = (i + 1.0F) / (wing + 1.0F);
         int a = Math.round(180.0F * frac);
         int c = CloverHudFade.tint(a << 24 | 1117970, alpha);
         g.fill(x + i, y, x + i + 1, y + height, c);
         g.fill(x + width - 1 - i, y, x + width - i, y + height, c);
      }
   }
}
