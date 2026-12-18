package com.blockclover.client.ui.relic;

import com.blockclover.client.relic.RelicCatalog;
import com.blockclover.client.relic.RelicView;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public final class RelicPageRules {
   public static final int COLS = 5;
   private static final String K = "blockclover.screen.relics.";

   private RelicPageRules() {
   }

   private static boolean empty(@Nullable String s) {
      return s == null || s.isEmpty();
   }

   public static RelicCatalog.Tome pickedTome(RelicPageRules.Page p, RelicView v) {
      RelicCatalog c = RelicCatalog.get();
      RelicCatalog.Tome t = c.tome(p.selTome());
      if (t == null) {
         t = c.tome(v.equippedTome());
      }

      if (t == null) {
         t = c.tomes.stream().filter(x -> v.owned(x.id())).findFirst().orElse(c.tomes.getFirst());
      }

      return t;
   }

   public static RelicCatalog.Scroll pickedScroll(RelicPageRules.Page p, RelicView v) {
      RelicCatalog c = RelicCatalog.get();
      RelicCatalog.Scroll s = c.scroll(p.selScroll());
      if (s == null) {
         s = c.scroll(v.equippedScroll());
      }

      if (s == null) {
         s = c.scrolls.stream().filter(x -> v.count(x.id()) > 0).findFirst().orElse(c.scrolls.getFirst());
      }

      return s;
   }

   public static String picked(RelicPageRules.Page p, RelicView v) {
      return p.section().equals("tomes") ? pickedTome(p, v).id() : pickedScroll(p, v).id();
   }

   public static RelicPageRules.Gate equipGate(RelicView view, String slot, String id) {
      String worn = slot.equals("tome") ? view.equippedTome() : view.equippedScroll();
      if (slot.equals("tome") && !view.owned(id)) {
         return new RelicPageRules.Gate("blockclover.screen.relics.button.not_won", true, null, "blockclover.screen.relics.refused.not_owned");
      } else if (slot.equals("scroll") && !view.seen(id)) {
         return new RelicPageRules.Gate("blockclover.screen.relics.button.not_found", true, null, "blockclover.screen.relics.refused.none_held");
      } else if (slot.equals(view.casting())) {
         return new RelicPageRules.Gate("blockclover.screen.relics.button.casting", true, null, "blockclover.screen.relics.refused.casting");
      } else if (id.equals(worn)) {
         return new RelicPageRules.Gate("blockclover.screen.relics.button.unequip", false, "", null);
      } else {
         return slot.equals("scroll") && view.count(id) < 1
            ? new RelicPageRules.Gate("blockclover.screen.relics.button.none_held", true, null, "blockclover.screen.relics.refused.none_held")
            : new RelicPageRules.Gate("blockclover.screen.relics." + (empty(worn) ? "button.equip" : "button.swap"), false, id, null);
      }
   }

   public static RelicPageRules.Gate gate(RelicPageRules.Page p, RelicView v) {
      return equipGate(v, p.slot(), picked(p, v));
   }

   public static RelicPageRules.Page click(RelicPageRules.Page p, String id) {
      if (id.equals("relic.slot.tome")) {
         return p.withSection("tomes");
      } else if (id.equals("relic.slot.scroll")) {
         return p.withSection("scrolls");
      } else if (id.startsWith("relic.tome.")) {
         return p.withTome(id.substring(11));
      } else {
         return id.startsWith("relic.scroll.") ? p.withScroll(id.substring(13)) : p;
      }
   }

   public static RelicPageRules.KeyResult key(RelicPageRules.Page p, RelicView v, String key) {
      String k = key.toLowerCase(Locale.ROOT);

      int[] dir = switch (k) {
         case "arrowleft", "a" -> new int[]{-1, 0};
         case "arrowright", "d" -> new int[]{1, 0};
         case "arrowup", "w" -> new int[]{0, -1};
         case "arrowdown", "s" -> new int[]{0, 1};
         default -> null;
      };
      if (k.equals(" ")) {
         return new RelicPageRules.KeyResult(true, p.withSection(p.section().equals("tomes") ? "scrolls" : "tomes"), false);
      } else if (k.equals("enter")) {
         return new RelicPageRules.KeyResult(true, p, true);
      } else if (dir == null) {
         return new RelicPageRules.KeyResult(false, p, false);
      } else {
         RelicCatalog c = RelicCatalog.get();
         if (p.section().equals("tomes")) {
            List<RelicCatalog.Tome> tomes = c.tomes;
            int i = tomes.indexOf(pickedTome(p, v)) + dir[1] + dir[0];
            return new RelicPageRules.KeyResult(true, p.withTome(tomes.get(Math.max(0, Math.min(tomes.size() - 1, i))).id()), false);
         } else {
            List<RelicCatalog.Scroll> scrolls = c.scrolls;
            int i = scrolls.indexOf(pickedScroll(p, v));
            int col = i % 5;
            int n = i + dir[0] + dir[1] * 5;
            if (n >= 0 && n < scrolls.size() && (dir[0] == 0 || col + dir[0] >= 0 && col + dir[0] < 5)) {
               p = p.withScroll(scrolls.get(n).id());
            }

            return new RelicPageRules.KeyResult(true, p, false);
         }
      }
   }

   public record Gate(String label, boolean off, @Nullable String id, @Nullable String refuse) {
   }

   public record KeyResult(boolean used, RelicPageRules.Page page, boolean act) {
   }

   public record Page(String section, @Nullable String selTome, @Nullable String selScroll) {
      public static final RelicPageRules.Page START = new RelicPageRules.Page("tomes", null, null);

      public RelicPageRules.Page withSection(String s) {
         return new RelicPageRules.Page(s, this.selTome, this.selScroll);
      }

      public RelicPageRules.Page withTome(@Nullable String id) {
         return new RelicPageRules.Page(this.section, id, this.selScroll);
      }

      public RelicPageRules.Page withScroll(@Nullable String id) {
         return new RelicPageRules.Page(this.section, this.selTome, id);
      }

      public String slot() {
         return this.section.equals("tomes") ? "tome" : "scroll";
      }
   }
}
