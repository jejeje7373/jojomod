package com.blockclover.client.exam;

import com.blockclover.BlockClover;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.CloverHudFade;
import com.blockclover.client.ui.hud.CloverHudProbe;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class KikkaSceneHud {
   private static final Resource HEAD = face("micro");
   private static final Resource TEXT = face("text");
   private static final Resource TITLE = face("display");
   private static final CloverUiTexture PLATE = new CloverUiTexture("kikka/captain");
   private static String lastName = "";
   private static String lastSquad = "";
   private static String cueId = "";
   private static int lastWidth;
   private static int cardWidth;
   private static int cardHeight;
   private static boolean lastCompact;
   private static final CloverHudFade LOADING = new CloverHudFade();
   @Nullable
   private static Component loadingLabel;

   private KikkaSceneHud() {
   }

   private static Resource face(String name) {
      return new Resource(BlockClover.id("farming/" + name));
   }

   private static Component words(String key, Resource face) {
      return Component.translatable("blockclover.kikka." + key).withStyle(s -> s.withFont(face));
   }

   public static void loading(GuiGraphicsExtractor g, boolean shown) {
      if (shown) {
         loadingLabel = words("loading_" + ClientKikka.scene(), TEXT);
      }

      double alpha = LOADING.step(shown, Util.getMillis());
      if (!(alpha <= 0.0) && loadingLabel != null) {
         Font font = Minecraft.getInstance().font;
         CloverTexelFrame f = QuestHud.frame();
         int width = Math.min(f.cols() - 10, font.width(loadingLabel) + 18);
         int x = f.cols() - width - 5;
         int y = Math.ceilDiv(QuestHud.trackerBottom() * f.guiScale(), f.t()) + 7 + LOADING.rise(QuestHud.reducedMotion());
         List<FormattedCharSequence> rows = font.split(loadingLabel, Math.max(1, width - 12));
         int h = 7 + rows.size() * 10;
         f.push(g.pose(), 0, 0);
         g.fill(x + 2, y, x + width - 2, y + h, CloverHudFade.tint(-552003309, alpha));
         g.fill(x, y + 2, x + width, y + h - 2, CloverHudFade.tint(-552003309, alpha));
         g.fill(x + 3, y + 1, x + width - 3, y + 2, CloverHudFade.tint(-5666235, alpha));
         g.fill(x + 3, y + h - 2, x + width - 3, y + h - 1, CloverHudFade.tint(-9413319, alpha));

         for (int i = 0; i < rows.size(); i++) {
            g.text(font, rows.get(i), x + 7, y + 4 + i * 10, CloverHudFade.tint(-1055027, alpha), false);
         }

         CloverHudProbe.drawn("kikka.loading", f, g.pose(), x, y, width, h, alpha);
         g.pose().popMatrix();
      }
   }

   public static void draw(GuiGraphicsExtractor g, String scene, double seconds, double veil) {
      LOADING.cut();
      if (scene.equals("arena") || scene.equals("arrival")) {
         CloverTexelFrame base = QuestHud.frame();
         int w = base.width();
         int h = base.height();
         int stageH = w < h && w <= 760 ? Math.min(w, h) : h;
         int bar = (h - stageH) / 2;
         int scale = w >= 580 && stageH >= 300 ? base.t() * 2 : base.t();
         CloverTexelFrame frame = new CloverTexelFrame(w, h, base.guiScale(), scale);
         if (bar > 0) {
            int barGui = (int)Math.ceil((double)bar / frame.guiScale());
            g.fill(0, 0, g.guiWidth(), barGui, -15724017);
            g.fill(0, g.guiHeight() - barGui, g.guiWidth(), g.guiHeight(), -15724017);
         }

         cueId = "";
         if (scene.equals("arrival") && seconds >= 5.4 && seconds < 10.5) {
            cueId = "location";
            frame.push(g.pose(), w / 2, bar + (int)Math.round(stageH * (h < 480 ? 0.08 : 0.13)));
            title(g, fade(seconds, 5.4, 10.5, 0.7, 0.48));
            g.pose().popMatrix();
         } else if (scene.equals("arena")) {
            for (KikkaCardPaint.Cue cue : KikkaCardPaint.CUES) {
               if (!(seconds < cue.start()) && !(seconds >= cue.end())) {
                  cueId = cue.id();
                  if (cue.card()) {
                     card(g, frame, stageH, bar, cue, fade(seconds, cue.start(), cue.end(), 0.24, 0.16));
                  } else {
                     frame.push(g.pose(), w / 2, bar + stageH - (int)Math.round(stageH * 0.05));
                     caption(g, cue, Math.min((int)(w * 0.88 / scale), 376), fade(seconds, cue.start(), cue.end(), 0.14, 0.12));
                     g.pose().popMatrix();
                  }
                  break;
               }
            }
         }

         if (veil > 0.0) {
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), colour(921870, veil));
         }
      }
   }

   private static void card(GuiGraphicsExtractor g, CloverTexelFrame frame, int stageH, int bar, KikkaCardPaint.Cue cue, double alpha) {
      int w = frame.width();
      int scale = frame.t();
      boolean compact = w < 580;
      int margin = (int)Math.round(compact ? 6.0 : Math.max(12.0, w * 0.023));
      int bottom = (int)Math.round(compact ? 4.0 : Math.max(6.0, stageH * 0.052));
      int available = (int)((w * (compact ? 0.37 : 0.392) - margin) / scale);
      String name = words("captain." + cue.id(), TITLE).getString();
      String squad = words("squad." + cue.id(), TEXT).getString();
      if (PLATE.id() == null || lastWidth != available || compact != lastCompact || !name.equals(lastName) || !squad.equals(lastSquad)) {
         CloverTexelSurface surface = KikkaCardPaint.paint(cue, name, squad, compact, available);
         PLATE.upload(surface);
         cardWidth = surface.w;
         cardHeight = surface.h;
         lastName = name;
         lastSquad = squad;
         lastWidth = available;
         lastCompact = compact;
      }

      frame.push(g.pose(), margin, bar + stageH - bottom - cardHeight * scale);
      PLATE.draw(g, 0, 0, 0, 0, cardWidth, cardHeight, colour(16777215, alpha));
      g.pose().popMatrix();
   }

   private static void title(GuiGraphicsExtractor g, double alpha) {
      Font font = Minecraft.getInstance().font;
      Component kingdom = words("kingdom", HEAD);
      g.text(font, kingdom, -font.width(kingdom) / 2, 0, colour(14401931, alpha), true);
      int radius = 44;

      for (int x = -radius; x < radius; x++) {
         double edge = Math.min(1.0, (radius - Math.abs(x)) / 15.0);
         g.fill(x, 12, x + 1, 13, colour(14401931, alpha * edge));
      }

      Component city = words("kikka", TITLE);
      g.pose().scale(2.0F);
      g.text(font, city, -font.width(city) / 2, 9, colour(16512482, alpha), true);
   }

   private static void caption(GuiGraphicsExtractor g, KikkaCardPaint.Cue cue, int maxWidth, double alpha) {
      Font font = Minecraft.getInstance().font;
      Component speaker = words(cue.speaker(), HEAD);
      Component line = words(cue.id(), TEXT);
      int width = Math.max(12, Math.min(maxWidth, Math.max(font.width(speaker), font.width(line)) + 30));
      List<FormattedCharSequence> rows = font.split(line, Math.max(1, width - 28));
      int h = 18 + 11 * rows.size();
      int x = -width / 2;
      int fade = Math.max(1, width / 8);
      g.fill(x + fade, -h, x + width - fade, 0, colour(1514004, alpha * 0.9));

      for (int i = 0; i < fade; i++) {
         int color = colour(1514004, alpha * 0.9 * i / fade);
         g.fill(x + i, -h, x + i + 1, 0, color);
         g.fill(x + width - i - 1, -h, x + width - i, 0, color);
      }

      g.text(font, speaker, -font.width(speaker) / 2, -h + 3, colour(14401931, alpha), true);

      for (int i = 0; i < rows.size(); i++) {
         FormattedCharSequence row = rows.get(i);
         g.text(font, row, -font.width(row) / 2, -h + 14 + i * 11, colour(16051932, alpha), true);
      }
   }

   private static double fade(double t, double start, double end, double entry, double exit) {
      return Math.clamp(Math.min((t - start) / entry, (end - t) / exit), 0.0, 1.0);
   }

   private static int colour(int rgb, double alpha) {
      return (int)Math.round(255.0 * Math.clamp(alpha, 0.0, 1.0)) << 24 | rgb;
   }

   public static String visibleCue() {
      return cueId;
   }

   public static void clear() {
      cueId = "";
      PLATE.retire();
   }
}
