package com.blockclover.client.worldevent;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.quest.WaypointGuideRules;
import com.blockclover.worldevent.EventDispatch;
import java.util.Locale;

final class FieldDispatchPaint {
   static final int WIDTH = 242;
   static final int HEIGHT = 84;

   private FieldDispatchPaint() {
   }

   static boolean terminal(String phase) {
      return phase.equals("complete") || phase.equals("failed");
   }

   static CloverTexelSurface paint(EventDispatch d, int seconds, String bearing, int distance, String keyName, FieldDispatchPaint.Words words) {
      StatSheetPaint.Pal p = StatSheetLayout.pal();
      CloverTexelSurface s = new CloverTexelSurface(242, 84);
      String phase = d.phase();
      boolean ended = terminal(phase);
      boolean muster = phase.equals("muster") || phase.equals("waiting");
      boolean live = !muster && !ended;
      boolean raid = live && d.kind().equals("witch_raid");
      boolean breaching = live && d.breach() > 0;
      boolean invite = d.member().equals("invite") && !ended;
      String goal = words.get(phase.equals("muster") ? "intro." + d.kind() : (phase.equals("waiting") ? "awaiting" : "phase." + phase));
      String hintKey = WaypointGuideRules.worldEventHintKey(d.kind(), phase, d.member(), bearing);
      String hint = hintKey.isEmpty() ? "" : words.get(hintKey);
      if (!ended && !bearing.isEmpty() && !bearing.equals("far") && !bearing.equals("arrived")) {
         hint = hint + " - " + words.get("distance", distance);
      }

      String counter = live
         ? (
            raid
               ? words.get("fallen", d.deaths(), d.limit())
               : (d.wave() > 0 ? words.get("wave", d.wave(), d.waves()) + "  " : "") + words.get("progress", d.progress(), d.goal())
         )
         : (!ended && d.member().equals("joined") ? words.get("enrolled") : "");
      if (breaching) {
         counter = words.get("breach", d.breach(), 18);
      }

      String x = d.kind();

      String mark = switch (x) {
         case "hold_point" -> "knock";
         case "herd_break" -> "drop_boar_tusk";
         case "road_relief" -> "drop_hollo_pouch";
         default -> "spell";
      };
      StatSheetPaint.panel(s, 1, 4, 237, 76, p, "cover", null, true, 29, 4, false);
      StatSheetPaint.panel(s, 5, 8, 229, 68, p, "page", p.tip, false, 71, 2, true);
      StatSheetPaint.medallion(s, 22, 23, 12, p, p.medal);
      StatSheetPaint.iconAt(s, mark, 18, 19, p.gold, p, true);
      s.type(words.get("site." + d.site()), 41, 13, CloverTexelSurface.Text.of("micro").colour(p.gold.l()));
      s.type(words.get(d.kind()), 41, 23, CloverTexelSurface.Text.of("display").colour(p.hi).maxWidth(134));
      if (!ended) {
         s.type(words.get(live ? "left_time" : "starts"), 224, 13, CloverTexelSurface.Text.of("micro").colour(p.textDim).align(CloverTexelSurface.Align.RIGHT));
         s.type(
            String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
            224,
            23,
            CloverTexelSurface.Text.of("text").colour(seconds <= 10 ? p.bad.l() : p.gold.hOrL()).align(CloverTexelSurface.Align.RIGHT)
         );
      }

      s.rect(13, 38, 211, 1, p.gold.d());
      s.type(goal, 13, 43, CloverTexelSurface.Text.of("text").colour(p.text).maxWidth(211));
      int x = 13;
      if (invite) {
         x += StatSheetPaint.keycap(s, x, 55, keyName, p) + 4;
      }

      int counterWidth = Math.min(96, CloverTexelSurface.measure(counter, "micro", null, 1));
      int hintWidth = counter.isEmpty() ? 224 - x : Math.min(130, 224 - counterWidth - 4 - x);
      s.type(hint, x, 56, CloverTexelSurface.Text.of("text").colour(p.gold.hOrL()).maxWidth(hintWidth));
      s.type(
         counter,
         224,
         58,
         CloverTexelSurface.Text.of("micro").colour(!raid && !breaching ? p.textDim : p.bad.l()).align(CloverTexelSurface.Align.RIGHT).maxWidth(96)
      );
      int total = raid ? d.limit() : d.goal();
      int done = raid ? d.deaths() : d.progress();
      if (breaching) {
         total = 18;
         done = d.breach();
      }

      if (live && total > 0) {
         s.rect(13, 69, 211, 3, p.track);
         s.rect(13, 69, (int)Math.round(211.0 * Math.min(1.0, (double)done / total)), 3, !raid && !breaching ? p.gold.l() : p.bad.l());
      }

      return s;
   }

   @FunctionalInterface
   interface Words {
      String get(String var1, Object... var2);
   }
}
