package com.blockclover.client.cutscene;

import com.blockclover.BlockClover;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.CloverHudFade;
import com.blockclover.client.ui.hud.CloverHudProbe;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.cutscene.HageOverlookCutsceneData;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.util.Util;

final class OverlookCutsceneHud {
   private static final Resource HEAD = new Resource(BlockClover.id("farming/micro"));
   private static final Resource TITLE = new Resource(BlockClover.id("farming/display"));
   private static final CloverHudFade SKIP = new CloverHudFade();
   private static final int CAP_W = 420;
   private static final int CAP_H = 48;
   private static final int CAP_PAD = 14;
   private static final int CAP_LINE = 11;
   private static final CloverUiTexture CAPTION = new CloverUiTexture("overlook_caption");
   private static final CloverTexelSurface CAPTION_S = new CloverTexelSurface(420, 48);
   private static String paintedCaption = "";
   private static int[] captionRect = new int[]{0, 0, 0, 0};

   private OverlookCutsceneHud() {
   }

   static void draw(GuiGraphicsExtractor g, DeltaTracker dt) {
      HageOverlookCutsceneData.CameraFrame frame = ClientOverlookCutscene.active() ? ClientOverlookCutscene.currentFrame() : null;
      if (frame == null) {
         SKIP.cut();
      } else {
         Minecraft mc = Minecraft.getInstance();
         Font font = mc.font;
         double seconds = ClientOverlookCutscene.seconds(dt.getGameTimeDeltaPartialTick(false));
         double out = ClientOverlookCutscene.overlayFadeOut();
         CloverTexelFrame hud = QuestHud.frame();
         boolean onScreen = !ClientOverlookCutscene.holding() && frame.shot().equals(ClientOverlookCutscene.presentedShot());
         if (onScreen && frame.title() != null) {
            int w = hud.width();
            int h = hud.height();
            int scale = w >= 580 && h >= 300 ? hud.t() * 2 : hud.t();
            CloverTexelFrame tf = new CloverTexelFrame(w, h, hud.guiScale(), scale);
            double alpha = fade(seconds, frame.title().start(), frame.title().end(), 0.55, out > 0.0 ? out : 0.45);
            if (alpha > 0.01) {
               tf.push(g.pose(), w / 2, (int)Math.round(h * (h < 480 ? 0.08 : 0.13)));
               MutableComponent sub = Component.translatable(frame.title().subKey()).withStyle(s -> s.withFont(HEAD));
               g.text(font, sub, -font.width(sub) / 2, 0, colour(14401931, alpha), true);
               int radius = 52;

               for (int x = -radius; x < radius; x++) {
                  double edge = Math.min(1.0, (radius - Math.abs(x)) / 16.0);
                  g.fill(x, 12, x + 1, 13, colour(14401931, alpha * edge));
               }

               MutableComponent main = Component.translatable(frame.title().mainKey()).withStyle(s -> s.withFont(TITLE));
               g.pose().scale(2.0F);
               g.text(font, main, -font.width(main) / 2, 9, colour(16512482, alpha), true);
               g.pose().popMatrix();
            }
         }

         hud.push(g.pose(), 0, 0);
         int cols = hud.cols();
         int rows = hud.rows();
         if (onScreen && frame.caption() != null) {
            double alpha = fade(seconds, frame.caption().start(), frame.caption().end(), 0.3, out > 0.0 ? out : 0.3);
            if (alpha > 0.01) {
               String text = Component.translatable(frame.caption().key()).getString();
               if (!text.equals(paintedCaption) || CAPTION.id() == null) {
                  captionRect = paintCaption(text);
                  CAPTION.upload(CAPTION_S);
                  paintedCaption = text;
               }

               int x = (cols - 420) / 2;
               int y = "mouth_1".equals(frame.caption().id()) ? Math.round(rows * 0.03F) : rows - captionRect[3] - 16;
               CAPTION.draw(g, x, y, 0, 0, 420, 48, CloverHudFade.tint(-1, alpha));
               CloverHudProbe.drawn("overlook.caption", hud, g.pose(), x + captionRect[0], y + captionRect[1], captionRect[2], captionRect[3], alpha);
            }
         }

         if (SKIP.step(ClientOverlookCutscene.skippable(), Util.getMillis()) > 0.0) {
            Component skip = Component.translatable("cutscene.blockclover.overlook.skip").withStyle(s -> s.withFont(HEAD));
            int sw = font.width(skip) + 16;
            int sx = cols - sw - 10;
            int sy = 10 + SKIP.rise(QuestHud.reducedMotion());
            ribbon(g, sx, sy, sw, 15, SKIP.alpha());
            g.text(font, skip, sx + 8, sy + 4, CloverHudFade.tint(-2634574, SKIP.alpha()), false);
            CloverHudProbe.drawn("overlook.skip", hud, g.pose(), sx, sy, sw, 15, SKIP.alpha());
         }

         g.pose().popMatrix();
      }
   }

   private static int[] paintCaption(String text) {
      CloverTexelSurface s = CAPTION_S;
      Arrays.fill(s.data, 0);
      StatSheetPaint.Pal p = StatSheetLayout.pal();
      List<String> lines = wrap(text, 388);
      int tw = 0;

      for (String line : lines) {
         tw = Math.max(tw, CloverTexelSurface.measure(line, "text", null, 1));
      }

      int w = Math.min(416, tw + 28);
      int h = Math.min(44, 12 + 11 * lines.size());
      int x = (420 - w) / 2;
      int y = 1;
      StatSheetPaint.panel(s, x, y, w, h, p, "cover", null, true, 97, 3, true);

      for (int i = 0; i < lines.size(); i++) {
         s.type(
            lines.get(i), 210, y + 7 + i * 11, CloverTexelSurface.Text.of("text").colour(p.text).shadow(p.textShadow).align(CloverTexelSurface.Align.CENTRE)
         );
      }

      return new int[]{x, y, w, h};
   }

   private static List<String> wrap(String text, int max) {
      List<String> lines = new ArrayList<>();
      StringBuilder line = new StringBuilder();

      for (String word : text.split(" ")) {
         String next = line.isEmpty() ? word : line + " " + word;
         if (!line.isEmpty() && CloverTexelSurface.measure(next, "text", null, 1) > max) {
            lines.add(line.toString());
            line = new StringBuilder(word);
         } else {
            line = new StringBuilder(next);
         }
      }

      if (!line.isEmpty()) {
         lines.add(line.toString());
      }

      return lines.size() > 3 ? lines.subList(0, 3) : lines;
   }

   private static void ribbon(GuiGraphicsExtractor g, int x, int y, int width, int height, double alpha) {
      int wing = Math.min(20, width / 4);
      int core = colour(1117970, 0.72 * alpha);
      g.fill(x + wing, y, x + width - wing, y + height, core);
      g.fill(x + wing, y, x + width - wing, y + 1, colour(14860922, 0.42 * alpha));
      g.fill(x + wing, y + height - 1, x + width - wing, y + height, colour(14860922, 0.28 * alpha));

      for (int i = 0; i < wing; i++) {
         double frac = (i + 1.0) / (wing + 1.0);
         int c = colour(1117970, 0.72 * alpha * frac);
         g.fill(x + i, y, x + i + 1, y + height, c);
         g.fill(x + width - 1 - i, y, x + width - i, y + height, c);
      }
   }

   private static double fade(double t, double start, double end, double entry, double exit) {
      return Math.clamp(Math.min((t - start) / entry, (end - t) / exit), 0.0, 1.0);
   }

   private static int colour(int rgb, double alpha) {
      return (int)Math.round(255.0 * Math.clamp(alpha, 0.0, 1.0)) << 24 | rgb;
   }
}
