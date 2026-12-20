package com.blockclover.client.quest;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.paint.CloverTexelSurface.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

record QuestInstruction(String text, List<QuestInstruction.KeySpan> keys) {
   private static final Pattern BINDING = Pattern.compile("\\{(key\\.[\\w.]+)}");

   static QuestInstruction resolve(String template) {
      if (template.indexOf("{key.") < 0) {
         return new QuestInstruction(template, List.of());
      } else {
         template = template.strip().replaceAll("\\s+", " ");
         Matcher matcher = BINDING.matcher(template);
         StringBuilder out = new StringBuilder();
         ArrayList<QuestInstruction.KeySpan> keys = new ArrayList<>();

         int from;
         for (from = 0; matcher.find(); from = matcher.end()) {
            out.append(template, from, matcher.start());
            int start = out.length();
            out.append(((Component)KeyMapping.createNameSupplier(matcher.group(1)).get()).getString());
            keys.add(new QuestInstruction.KeySpan(start, out.length()));
         }

         out.append(template, from, template.length());
         return new QuestInstruction(out.toString(), List.copyOf(keys));
      }
   }

   List<String> lines(int width) {
      return StatSheetPaint.wrapWords(this.text, "text", width, null);
   }

   List<String> keyNames() {
      return this.keys.stream().map(key -> this.text.substring(key.start(), key.end())).toList();
   }

   int draw(CloverTexelSurface s, int x, int y, List<String> lines, int lineHeight, int ink) {
      Text face = QuestPaint.text(ink);
      int offset = 0;

      for (String line : lines) {
         s.type(line, x, y, face);
         if (!this.keys.isEmpty()) {
            int start = this.text.indexOf(line, offset);
            if (start >= 0) {
               for (QuestInstruction.KeySpan key : this.keys) {
                  int left = Math.max(start, key.start());
                  int right = Math.min(start + line.length(), key.end());
                  if (left < right) {
                     int pos = left - start;
                     int px = x + CloverTexelSurface.measure(line.substring(0, pos + 1), face) - CloverTexelSurface.measure(line.substring(pos, pos + 1), face);
                     String label = this.text.substring(left, right);
                     int width = CloverTexelSurface.measure(label, face);
                     s.rect(px - 1, y - 1, width + 2, 9, QuestPaint.P.keycap);
                     s.hline(px - 1, y + 7, width + 2, QuestPaint.P.gold.d());
                     s.type(label, px, y, face.colour(QuestPaint.P.keyInk).shadow(null));
                  }
               }

               offset = start + line.length();
            }
         }

         y += lineHeight;
      }

      return y;
   }

   record KeySpan(int start, int end) {
   }
}
