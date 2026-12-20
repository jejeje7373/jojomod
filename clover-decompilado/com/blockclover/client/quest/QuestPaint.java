package com.blockclover.client.quest;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.ManaEssenceIcon;
import com.blockclover.client.ui.paint.RelicPaint;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.paint.CloverTexelSurface.Align;
import com.blockclover.client.ui.paint.CloverTexelSurface.Text;
import com.blockclover.client.ui.paint.CloverUiThemes.Tones;
import com.blockclover.client.ui.paint.StatSheetPaint.Mask;
import com.blockclover.client.ui.paint.StatSheetPaint.Pal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

final class QuestPaint {
   static final Pal P = StatSheetLayout.pal();
   static final int DLG_W = 500;
   static final int DLG_H = 140;
   private static final int BOX_Y = 22;
   private static final int BOX_W = 496;
   private static final int BOX_H = 114;
   private static final int PAGE_X = 94;
   private static final int PAGE_Y = 32;
   private static final int PAGE_W = 392;
   private static final int PAGE_H = 88;
   static final int[] DLG_WELL = new int[]{15, 44, 70, 70};
   static final int DLG_TEXT_X = 106;
   static final int DLG_TEXT_Y = 45;
   static final int DLG_TEXT_W = 368;
   static final int DLG_LINE = 11;
   static final int DLG_LINES = 4;
   private static final int REPLY_H = 13;
   static final int TRK_W = 196;
   static final int TRK_SURFACE_W = 200;
   static final int TRK_SURFACE_H = 272;
   private static final String[][] PERIOD = new String[][]{
      {"..l..", ".lhl.", "lhhhl", ".lhl.", "..l.."},
      {".lhl.", "lhhhl", "lhhhl", "lhhhl", ".lhl."},
      {".....", ".lhl.", "lhhhl", "ddddd", "....."},
      {".hl..", "hl...", "hl...", "hl..l", ".hll."}
   };
   private static final String[] PIN = new String[]{".dbd.", "dblbd", ".dbd.", "..d..", "..d.."};
   private static final String[] CHECK = new String[]{".....l", "....l.", "l..l..", ".ll..."};
   static final int TOAST_W = 320;
   static final int TOAST_H = 96;
   static final int CELL = 16;
   static final int PIN_CELL = 0;
   static final int MAIN_CELL = 1;
   static final int OFFER_CELL = 2;
   static final int SIDE_CELL = 3;
   static final int IDLE_CELL = 4;
   static final int ARROW_CELL = 5;
   static final int MARK_CELLS = 13;
   private static final String[] GEM = new String[]{
      ".....e.....",
      "....ehe....",
      "...ehlbe...",
      "..ehlbbbe..",
      ".ehlbGgbde.",
      "ehlbGGGgbde",
      ".elbbGgbde.",
      "..elbbbde..",
      "...elbde...",
      "....ede....",
      ".....e.....",
      "...........",
      ".....b.....",
      "...........",
      ".....d....."
   };
   private static final String[] BANG = new String[]{
      ".eeeee.",
      "ehhlbbe",
      "ehllbde",
      "ehlbbde",
      ".elbde.",
      ".elbde.",
      ".elbde.",
      "..ebe..",
      "..ebe..",
      "..eee..",
      ".......",
      "..eee..",
      ".elGde.",
      ".elgde.",
      "..eee.."
   };
   private static final String[] BUBBLE = new String[]{
      ".eeeeeeeee.", "ellllllllbe", "elbbbbbbbde", "elbibibibde", "elbbbbbbbde", "ebddddddde.", ".eeebdeeee.", "...ebe.....", "....e......"
   };
   private static final String[] ARROW_N = new String[]{
      ".....e.....",
      "....ehe....",
      "...ehlbe...",
      "..ehlbbbe..",
      ".ehlbbbbde.",
      "ehlbbbbbbde",
      "eeeelbdeeee",
      "...elbde...",
      "...elbde...",
      "...ebdde...",
      "...eeeee..."
   };
   private static final String[] ARROW_NE = new String[]{
      "...eeeeeeee",
      "...ehhlllbe",
      "....ebbbbde",
      ".....elbbde",
      "....elbbbde",
      "...elbbebde",
      "..elbbe.ede",
      ".elbbe..eee",
      "elbbe......",
      "ebde.......",
      "eee........"
   };
   static final int PILL_W = 72;
   static final int PILL_H = 11;
   static final int NAME_W = 240;
   static final int NAME_H = 18;
   static final int PROMPT_W = 240;
   static final int PROMPT_H = 17;

   private QuestPaint() {
   }

   static Text text(int colour) {
      return Text.of("text").colour(colour).shadow(P.textShadow);
   }

   static Text micro(int colour) {
      return Text.of("micro").colour(colour).tracking(1);
   }

   static void clear(CloverTexelSurface s) {
      Arrays.fill(s.data, 0);
   }

   static void cutCorners(CloverTexelSurface s, int x, int y, int w, int h, int cut) {
      for (int j = 0; j < cut; j++) {
         for (int i = 0; i < cut - j; i++) {
            s.data[(y + j) * s.w + x + i] = 0;
            s.data[(y + j) * s.w + x + w - 1 - i] = 0;
            s.data[(y + h - 1 - j) * s.w + x + i] = 0;
            s.data[(y + h - 1 - j) * s.w + x + w - 1 - i] = 0;
         }
      }
   }

   static void hair(CloverTexelSurface s, int x, int y, int w, int colour, int seed) {
      for (int i = 0; i < w; i++) {
         int e = Math.min(i, w - 1 - i);
         if (CloverTexelSurface.hash01(x + i, y, seed) < (e < 16 ? e / 16.0 : 1.0)) {
            s.px(x + i, y, colour);
         }
      }
   }

   private static void caps(CloverTexelSurface s, int x, int y, int w, int h, int arm) {
      StatSheetPaint.cornerCap(s, x, y, "tl", P, arm);
      StatSheetPaint.cornerCap(s, x + w - 1, y, "tr", P, arm);
      StatSheetPaint.cornerCap(s, x, y + h - 1, "bl", P, arm);
      StatSheetPaint.cornerCap(s, x + w - 1, y + h - 1, "br", P, arm);
   }

   static int hint(CloverTexelSurface s, int right, int y, String key, String label) {
      int lw = CloverTexelSurface.measure(label, "micro", 1, 1);
      s.type(label, right - lw, y + 2, micro(P.textDim));
      int kw = Math.max(9, CloverTexelSurface.measure(key, "micro", null, 1) + 6);
      StatSheetPaint.keycap(s, right - lw - 4 - kw, y, key, P);
      return right - lw - 4 - kw - 10;
   }

   static void dialogue(CloverTexelSurface s, QuestPaint.Dialogue m) {
      clear(s);
      StatSheetPaint.field(s, 0, 22, 496, 114, P.cover, "cover", 71);
      StatSheetPaint.rim(s, 0, 22, 496, 114, P, 4, P.gold, false);
      StatSheetPaint.tooling(s, 6, 28, 484, 102, P.cover, 3);
      StatSheetPaint.panel(s, 94, 32, 392, 88, P, "page", null, true, 73, 3, false);
      caps(s, 94, 32, 392, 88, 12);
      int fx = DLG_WELL[0] - 3;
      int fy = DLG_WELL[1] - 3;
      int fw = DLG_WELL[2] + 6;
      StatSheetPaint.dropShadow(s, fx, fy, fw, fw, P, 3);
      s.rect(fx, fy, fw, fw, P.medal);

      for (int j = 0; j < fw; j++) {
         for (int i = 0; i < fw; i++) {
            double d = StatSheetPaint.hypot(i - fw / 2.0, j - fw * 0.42) / (fw * 0.72);
            if (CloverTexelSurface.hash01(fx + i, fy + j, 77) < (d - 0.45) * 1.5) {
               s.px(fx + i, fy + j, CloverTexelSurface.shade(P.medal, -0.45));
            } else if (CloverTexelSurface.hash01(fx + i, fy + j, 79) < (0.4 - d) * 0.5) {
               s.px(fx + i, fy + j, CloverTexelSurface.shade(P.medal, 0.1));
            }
         }
      }

      StatSheetPaint.rim(s, fx, fy, fw, fw, P, 2, P.gold, true);
      caps(s, fx, fy, fw, fw, 12);
      if (m.crest()) {
         int cx = fx + fw / 2;
         int cy = fy + fw / 2;
         StatSheetPaint.medallion(s, cx, cy, 19, P, P.medal);
         StatSheetPaint.cloverSprig(s, cx, cy, P, null);
      }

      Mask margin = (x, yx) -> yx > 121 && yx < 134 || yx < 31 && yx > 23;
      StatSheetPaint.vine(s, StatSheetPaint.vinePath(98, 128, 1, 0, 150, 2.0, 52.0, 0.6), P, 3, 11, 30, new int[]{96}, margin);
      StatSheetPaint.vine(s, StatSheetPaint.vinePath(476, 28, -1, 0, 120, 2.0, 50.0, 3.4), P, 9, 11, 30, new int[]{70}, margin);
      caps(s, 0, 22, 496, 114, 22);
      int pw = Math.max(92, CloverTexelSurface.measure(m.speaker(), "display", 2, 1) + 20);
      StatSheetPaint.plate(s, 10 + (pw + 1) / 2, 15, m.speaker(), P, 92);
      List<String> replies = m.replies();
      int foot = 113;
      if (replies.size() == 1) {
         int right = 474;
         int lw = s.type(replies.get(0), right, foot - 9, text(P.head).align(Align.RIGHT));
         StatSheetPaint.diamond(s, right - lw - 10, foot - 8, P, true);
      } else {
         int cellW = 180;
         int rows = (replies.size() + 1) / 2;

         for (int k = 0; k < replies.size(); k++) {
            int cx = 106 + k % 2 * (cellW + 8);
            int cy = foot - (rows - k / 2) * 14;
            boolean on = k == m.selected();
            if (on) {
               StatSheetPaint.band(s, cx, cy, cellW, 13, P, true);
            }

            StatSheetPaint.keycap(s, cx + 5, cy + 2, String.valueOf(k + 1), P, on ? P.gold.l() : P.keycap, P.keyInk);
            s.type(replies.get(k), cx + 20, cy + 3, text(on ? P.hi : P.textDim).maxWidth(cellW - 26));
         }
      }

      if (!m.keyConfirm().isEmpty()) {
         int y = 122;
         int right = hint(s, 470, y, m.keyLeave(), m.leave());
         hint(s, right, y, m.keyConfirm(), m.confirm());
      }
   }

   static int[] replyCell(int k, int replies) {
      int cellW = 180;
      int foot = 113;
      return new int[]{106 + k % 2 * (cellW + 8), foot - ((replies + 1) / 2 - k / 2) * 14, cellW, 13};
   }

   static int replyAt(int x, int y, int replies) {
      for (int k = 0; replies > 1 && k < replies; k++) {
         int[] c = replyCell(k, replies);
         if (x >= c[0] && x < c[0] + c[2] && y >= c[1] && y < c[1] + c[3]) {
            return k;
         }
      }

      return -1;
   }

   static int replyRows(int replies) {
      return replies <= 1 ? 1 : (replies + 1) / 2;
   }

   static int dialogueLines(int replies) {
      int free = 66 - replyRows(replies) * 14;
      return Math.max(1, Math.min(4, free / 11));
   }

   static void dialogueText(CloverTexelSurface s, List<String> lines) {
      clear(s);

      for (int i = 0; i < lines.size(); i++) {
         s.type(lines.get(i), 0, i * 11, text(P.text));
      }
   }

   static int tracker(CloverTexelSurface s, QuestPaint.Tracker m) {
      clear(s);
      int inner = 170;
      List<String> title = StatSheetPaint.wrapWords(m.title(), "display", 178, null);
      List<String> step = m.step().lines(inner);
      List<QuestPaint.Idea> ideas = m.ideas();
      List<String> hint = !m.hint().text().isEmpty() && (!m.compact() || !ideas.isEmpty()) ? m.hint().lines(inner) : List.of();
      List<String> counter = m.counter().isEmpty() ? List.of() : StatSheetPaint.wrapWords(m.counter(), "text", inner, null);
      List<String> completed = m.completed().isEmpty() ? List.of() : StatSheetPaint.wrapWords(m.completed(), "text", inner - 10, null);
      boolean clock = !m.compact() && !m.clock().isEmpty();
      int h = 19
         + title.size() * 12
         + 4
         + step.size() * 10
         + (m.round().isEmpty() ? 0 : 9)
         + (counter.isEmpty() ? 0 : 7 + counter.size() * 10)
         + completed.size() * 10
         + (m.where().isEmpty() ? 0 : 10)
         + (hint.isEmpty() ? 0 : 3 + hint.size() * 10)
         + (ideas.isEmpty() ? 0 : 14 + ideas.size() * 18)
         + (clock ? 17 : 6);
      StatSheetPaint.panel(s, 0, 0, 196, h, P, "page", null, false, 81, 3, true);
      cutCorners(s, 0, 0, 196, h, 3);
      StatSheetPaint.cloverBullet(s, 8, 7, P);
      s.type(m.kind(), 19, 7, micro(P.head).tracking(2));
      if (!m.level().isEmpty()) {
         s.type(m.level(), 187, 7, micro(m.low() ? P.down : P.textDim).align(Align.RIGHT));
      }

      hair(s, 6, 15, 184, P.gold.d(), 31);
      int y = 20;

      for (String line : title) {
         s.type(line, 9, y, Text.of("display").colour(P.hi).shadow(P.ink));
         y += 12;
      }

      y += 3;
      StatSheetPaint.diamond(s, 8, y + 1, P, true);
      y = m.step().draw(s, 17, y, step, 10, m.blocked() ? P.down : P.text);
      if (!m.round().isEmpty()) {
         s.type(m.round(), 17, y, micro(P.head));
         y += 9;
      }

      for (String line : counter) {
         s.type(line, 17, y, text(P.gold.hOrL()));
         y += 10;
      }

      if (!counter.isEmpty()) {
         meter(s, 17, y, inner, m.fraction());
         y += 7;
      }

      if (!completed.isEmpty()) {
         s.sprite(17, y, CHECK, P.gold.palette(null));

         for (String line : completed) {
            s.type(line, 27, y, text(P.up));
            y += 10;
         }
      }

      if (!m.where().isEmpty()) {
         s.sprite(17, y + 1, PIN, P.gold.palette(null));
         s.type(m.where(), 25, y + 1, micro(P.head).maxWidth(162));
         y += 10;
      }

      if (!hint.isEmpty()) {
         y += 3;
         y = m.hint().draw(s, 17, y, hint, 10, P.textMute);
      }

      if (!ideas.isEmpty()) {
         hair(s, 17, y + 2, 170, P.gold.d(), 37);
         int keyWidth = StatSheetPaint.keycap(s, 17, y + 4, m.journalKey(), P);
         s.type(m.waiting(), 21 + keyWidth, y + 6, micro(P.head).maxWidth(Math.max(1, inner - keyWidth - 4)));
         y += 14;

         for (QuestPaint.Idea idea : ideas) {
            s.rect(19, y + 2, 2, 2, P.gold.b());
            s.type(idea.title(), 25, y, micro(P.hi).maxWidth(162));
            s.type(idea.destination(), 25, y + 8, micro(P.textDim).maxWidth(162));
            y += 18;
         }
      }

      if (clock) {
         int by = h - 15;
         StatSheetPaint.band(s, 3, by, 190, 12, P, false);
         s.sprite(9, by + 4, PERIOD[Math.floorMod(m.period(), PERIOD.length)], P.gold.palette(null));
         s.type(m.clock(), 18, by + 4, micro(P.textDim).maxWidth(168));
      }

      return h;
   }

   static void meter(CloverTexelSurface s, int x, int y, int w, double frac) {
      s.rect(x, y, w, 5, P.ink);
      s.rect(x + 1, y + 1, w - 2, 3, P.track);
      int fill = (int)Math.round((w - 2) * frac);
      if (fill > 0) {
         s.hline(x + 1, y + 1, fill, P.xp.l());
         s.hline(x + 1, y + 2, fill, P.xp.b());
         s.hline(x + 1, y + 3, fill, P.xp.d());
         s.px(x + fill, y + 1, P.bright);
      }
   }

   static int toast(CloverTexelSurface s, QuestPaint.Toast m) {
      clear(s);
      int cx = 160;
      if (m.banner()) {
         int lw = CloverTexelSurface.measure(m.label(), "micro", 1, 1) + 22;
         StatSheetPaint.button(s, cx - lw / 2, 0, lw, 13, P, "on", m.label(), "micro");
         StatSheetPaint.diamond(s, cx - lw / 2 - 9, 4, P, true);
         StatSheetPaint.diamond(s, cx + lw / 2 + 4, 4, P, true);
         return 14 + StatSheetPaint.plate(s, cx, 14, m.text(), P, 130)[3] + 1;
      } else {
         boolean icon = !m.icon().isEmpty();
         boolean label = !m.label().isEmpty();
         int maxLines = Math.max(1, (84 - (label ? 9 : 0)) / 10);
         List<String> wrapped = StatSheetPaint.wrapWords(m.text(), "text", 232, null);
         List<String> lines = wrapped.size() > maxLines ? wrapped.subList(0, maxLines) : wrapped;
         int tw = CloverTexelSurface.measure(m.label(), "micro", 1, 1);

         for (String line : lines) {
            tw = Math.max(tw, CloverTexelSurface.measure(line, "text", null, 1));
         }

         boolean relic = m.icon().startsWith("relic:");
         boolean essence = "mana_essence".equals(m.icon());
         int inset = !relic && !essence ? (icon ? 25 : 9) : 30;
         int w = Math.min(318, tw + inset + 9);
         int h = 12 + (label ? 9 : 0) + lines.size() * 10;
         int x = cx - w / 2;
         StatSheetPaint.panel(s, x, 0, w, h, P, "page", P.tip, false, 61, 2, true);
         cutCorners(s, x, 0, w, h, 2);
         if (relic) {
            RelicPaint.paintReceipt(s, x + 8, (h - 16) / 2, m.icon().substring(6), P);
         } else if (essence) {
            ManaEssenceIcon.draw(s, x + 8, (h - 15) / 2, 15);
         } else if (icon) {
            StatSheetPaint.iconAt(s, m.icon(), x + 9, (h - 9) / 2, m.bad() ? P.bad : P.gold, P, true);
         }

         int tx = x + inset;
         int textMaxW = Math.max(16, w - inset - 9);
         int y = 6;
         if (label) {
            s.type(m.label(), tx, y, micro(m.bad() ? P.down : P.head).maxWidth(textMaxW));
            y += 9;
         }

         for (String line : lines) {
            s.type(line, tx, y, text(P.hi).maxWidth(textMaxW));
            y += 10;
         }

         return h;
      }
   }

   private static Map<Character, Integer> markTones(Tones t, Tones gem) {
      Map<Character, Integer> p = t.palette(null);
      p.put('e', CloverTexelSurface.shade(t.d(), -0.55));
      p.put('h', t.hOrL());
      p.put('G', gem.hOrL());
      p.put('g', gem.b());
      p.put('i', P.parchInk);
      return p;
   }

   private static String[] turn(String[] rows) {
      int n = rows.length;
      String[] out = new String[n];

      for (int j = 0; j < n; j++) {
         StringBuilder b = new StringBuilder(n);

         for (int i = 0; i < n; i++) {
            b.append(rows[n - 1 - i].charAt(j));
         }

         out[j] = b.toString();
      }

      return out;
   }

   private static void cell(CloverTexelSurface s, int cell, String[] rows, Map<Character, Integer> tones) {
      s.sprite(cell * 16 + (16 - rows[0].length()) / 2, (16 - rows.length) / 2, rows, tones);
   }

   static CloverTexelSurface marks() {
      CloverTexelSurface s = new CloverTexelSurface(208, 16);
      Map<Character, Integer> gold = markTones(P.gold, P.leaf);
      cell(s, 0, GEM, gold);
      cell(s, 1, BANG, markTones(P.gold, P.gold));
      cell(s, 2, BANG, gold);
      cell(s, 3, BANG, markTones(P.rarity.get("common"), P.rarity.get("common")));
      cell(s, 4, BUBBLE, markTones(new Tones(P.parch.d(), P.parch.b(), P.parch.l(), null), P.parch));
      String[] n = ARROW_N;
      String[] ne = ARROW_NE;

      for (int k = 0; k < 4; k++) {
         cell(s, 5 + k * 2, n, gold);
         cell(s, 5 + k * 2 + 1, ne, gold);
         n = turn(n);
         ne = turn(ne);
      }

      return s;
   }

   static void pill(CloverTexelSurface s, String text) {
      clear(s);
      int w = CloverTexelSurface.measure(text, "micro", 1, 1) + 10;
      int x = (72 - w) / 2;
      s.rect(x + 1, 0, w - 2, 11, P.ink);
      s.rect(x, 1, w, 9, P.ink);
      s.rect(x + 1, 1, w - 2, 9, P.band);
      s.hline(x + 2, 9, w - 4, P.gold.d());
      s.type(text, 36, 3, micro(P.hi).align(Align.CENTRE));
   }

   static void name(CloverTexelSurface s, String name) {
      clear(s);
      StatSheetPaint.plate(s, 120, 1, name, P, 60);
   }

   static void prompt(CloverTexelSurface s, String key, String label) {
      clear(s);
      int kw = Math.max(9, CloverTexelSurface.measure(key, "micro", null, 1) + 6);
      int w = kw + CloverTexelSurface.measure(label, "text", null, 1) + 18;
      int x = (240 - w) / 2;
      StatSheetPaint.panel(s, x, 0, w, 15, P, "parchment", null, false, 83, 2, true);
      StatSheetPaint.keycap(s, x + 5, 3, key, P);
      s.type(label, x + kw + 11, 4, Text.of("text").colour(P.ink));
   }

   record Dialogue(String speaker, List<String> replies, int selected, boolean crest, String keyConfirm, String confirm, String keyLeave, String leave) {
   }

   record Idea(String title, String destination) {
   }

   record Toast(boolean banner, String icon, String label, String text, boolean bad) {
   }

   record Tracker(
      String kind,
      String level,
      boolean low,
      String title,
      QuestInstruction step,
      String counter,
      String round,
      double fraction,
      String completed,
      String where,
      boolean blocked,
      QuestInstruction hint,
      String clock,
      int period,
      boolean compact,
      String waiting,
      String journalKey,
      List<QuestPaint.Idea> ideas
   ) {
   }
}
