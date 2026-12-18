package com.blockclover.client.ui.tutorial;

import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.stats.StatTutorialRules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class StatTutorialOverlay {
   private static final String K = "blockclover.tutorial.stats.";
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("stat_tutorial");
   private static final int CARD_X = 22;
   private static final int CARD_Y = 300;
   private static final int CARD_W = 272;
   private static final int CARD_H = 134;
   private static final int SKIP_W = 92;
   private static final int SKIP_H = 16;
   private static final int SKIP_X = 192;
   private static final int SKIP_Y = 408;
   private static final double DONE_SECONDS = 4.0;
   private final CloverTexelSurface surface = new CloverTexelSurface(840, 472);
   private final long opened = Util.getMillis();
   private boolean guided;
   private double doneAt = Double.NaN;
   @Nullable
   private Object painted;
   private boolean showing;
   private String tab = "status";

   @Nullable
   public StatTutorialRules.Step step(StatTutorialOverlay.View v) {
      return ClientStatTutorial.active() ? StatTutorialRules.step(v.tab(), v.pending(), v.waiting()) : null;
   }

   public boolean showing() {
      return this.showing;
   }

   private double seconds() {
      return (Util.getMillis() - this.opened) / 1000.0;
   }

   public void draw(GuiGraphicsExtractor g, StatTutorialOverlay.View v) {
      this.tab = v.tab();
      boolean active = ClientStatTutorial.active();
      double now = this.seconds();
      if (active) {
         this.guided = true;
      } else if (this.guided && Double.isNaN(this.doneAt) && !ClientStatTutorial.skipped()) {
         this.doneAt = now;
      }

      boolean done = !active && !Double.isNaN(this.doneAt) && now - this.doneAt < 4.0;
      this.showing = active || done;
      if (this.showing) {
         StatTutorialRules.Step step = active ? StatTutorialRules.step(v.tab(), v.pending(), v.waiting()) : null;
         List<StatSheetLayout.Region> targets = active ? targets(step, v.regions()) : List.of();
         int phase = (int)Math.floor(now * 4.0) & 3;
         boolean skipHover = active && v.pointer() != null && skipHit(v.pointer());
         List<Object> key = List.of(String.valueOf(step), targets, phase, skipHover, done);
         if (!Objects.equals(key, this.painted)) {
            this.paint(step, targets, phase, skipHover);
            TEXTURE.upload(this.surface);
            this.painted = key;
         }

         g.nextStratum();
         TEXTURE.draw(g, 0, 0);
      }
   }

   public boolean click(@Nullable int[] at) {
      if (at != null && this.showing && at[0] >= 22 && at[1] >= 300 && at[0] < 294 && at[1] < 434) {
         if ("status".equals(this.tab) || ClientStatTutorial.active() && skipHit(at)) {
            if (ClientStatTutorial.active() && skipHit(at)) {
               ClientStatTutorial.skip();
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public void closed() {
      if (ClientStatTutorial.active()) {
         ClientStatTutorial.dismissed();
      }
   }

   private static boolean skipHit(int[] at) {
      return at[0] >= 192 && at[1] >= 408 && at[0] < 284 && at[1] < 424;
   }

   static List<StatSheetLayout.Region> targets(@Nullable StatTutorialRules.Step step, List<StatSheetLayout.Region> regions) {
      List<StatSheetLayout.Region> out = new ArrayList<>();
      if (step == null) {
         return out;
      } else {
         for (StatSheetLayout.Region r : regions) {
            boolean hit = switch (step) {
               case OPEN_STATUS -> r.id().equals("tab.status");
               case PICK_STAT -> r.id().startsWith("plus.");
               case CONFIRM -> r.id().equals("confirm");
               case WAITING -> false;
            };
            if (hit) {
               out.add(r);
            }
         }

         return out;
      }
   }

   private static String tr(String key, Object... args) {
      return Component.translatable(key, args).getString();
   }

   private void paint(@Nullable StatTutorialRules.Step step, List<StatSheetLayout.Region> targets, int phase, boolean skipHover) {
      Arrays.fill(this.surface.data, 0);
      StatSheetPaint.Pal P = StatSheetLayout.pal();
      int grow = phase == 0 ? 0 : (phase == 2 ? 2 : 1);

      for (StatSheetLayout.Region r : targets) {
         ring(this.surface, r, grow, P);
      }

      if (!targets.isEmpty()) {
         StatSheetLayout.Region first = targets.get(0);
         pointer(this.surface, first.x() + first.w() / 2, first.y() - 5 - grow - (phase & 1), P);
      }

      this.card(step, skipHover, P);
   }

   private static void ring(CloverTexelSurface s, StatSheetLayout.Region r, int grow, StatSheetPaint.Pal P) {
      int pad = 3 + grow;
      int x = r.x() - pad;
      int y = r.y() - pad;
      int w = r.w() + 2 * pad;
      int h = r.h() + 2 * pad;
      frame(s, x - 1, y - 1, w + 2, h + 2, P.ink);
      frame(s, x, y, w, h, P.gold.l());
      frame(s, x + 1, y + 1, w - 2, h - 2, P.gold.d());
      frame(s, x + 2, y + 2, w - 4, h - 4, P.ink);

      for (int[] c : new int[][]{{x, y}, {x + w - 2, y}, {x, y + h - 2}, {x + w - 2, y + h - 2}}) {
         s.rect(c[0], c[1], 2, 2, P.hi);
      }
   }

   private static void frame(CloverTexelSurface s, int x, int y, int w, int h, int c) {
      s.hline(x + 1, y, w - 2, c);
      s.hline(x + 1, y + h - 1, w - 2, c);
      s.vline(x, y + 1, h - 2, c);
      s.vline(x + w - 1, y + 1, h - 2, c);
   }

   private static void pointer(CloverTexelSurface s, int cx, int tipY, StatSheetPaint.Pal P) {
      for (int row = 0; row < 6; row++) {
         int half = row + 1;
         int y = tipY - row;
         s.hline(cx - half - 1, y, 2 * half + 2, P.ink);
      }

      for (int row = 0; row < 5; row++) {
         int y = tipY - 1 - row;
         s.hline(cx - row, y, 2 * row + 1, row < 2 ? P.hi : P.gold.l());
      }

      s.rect(cx - 1, tipY - 11, 3, 6, P.ink);
      s.vline(cx, tipY - 10, 5, P.gold.l());
   }

   private void card(@Nullable StatTutorialRules.Step step, boolean skipHover, StatSheetPaint.Pal P) {
      CloverTexelSurface s = this.surface;
      StatSheetPaint.dropShadow(s, 22, 300, 272, 134, P, 3);
      StatSheetPaint.panel(s, 22, 300, 272, 134, P, "page", P.tip, false, 61, 2, true);
      int tx = 32;
      if (P.touches) {
         StatSheetPaint.cloverBullet(s, 32, 310, P);
         tx += 9;
      }

      String title = tr("blockclover.tutorial.stats.title").toUpperCase(Locale.ROOT);
      s.type(title, tx, 309, CloverTexelSurface.Text.of("text").colour(P.gold.hOrL()).shadow(P.ink));
      if (step != null && step != StatTutorialRules.Step.WAITING) {
         String n = tr("blockclover.tutorial.stats.step", step.ordinal() + 1, 3).toUpperCase(Locale.ROOT);
         s.type(n, 284, 310, CloverTexelSurface.Text.of("micro").colour(P.textDim).tracking(1).align(CloverTexelSurface.Align.RIGHT));
      }

      s.hline(32, 320, 252, P.gold.d());
      String key = Minecraft.getInstance().options.keyInventory.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
      String body = step == null ? tr("blockclover.tutorial.stats.done", key) : tr("blockclover.tutorial.stats." + step.name().toLowerCase(Locale.ROOT));
      int y = 327;

      for (String line : StatSheetPaint.wrapWords(body, "text", 252, null)) {
         s.type(line, 32, y, CloverTexelSurface.Text.of("text").colour(P.text).shadow(P.textShadow));
         y += 11;
      }

      if (step != null) {
         int esc = StatSheetPaint.keycap(s, 32, 411, "ESC", P);
         s.type(
            tr("blockclover.tutorial.stats.later").toUpperCase(Locale.ROOT),
            32 + esc + 4,
            413,
            CloverTexelSurface.Text.of("micro").colour(P.textMute).tracking(1)
         );
         StatSheetPaint.button(s, 192, 408, 92, 16, P, skipHover ? "hover" : "idle", tr("blockclover.tutorial.stats.skip"), "micro");
      }
   }

   public record View(String tab, int pending, List<StatSheetLayout.Region> regions, boolean waiting, @Nullable int[] pointer) {
   }
}
