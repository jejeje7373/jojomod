package com.blockclover.client.ui.battle;

import com.blockclover.client.relic.RelicCatalog;
import com.blockclover.client.relic.RelicView;
import org.jspecify.annotations.Nullable;

public final class RelicSlotsRules {
   public static final int W = 64;
   public static final int H = 55;
   public static final int BODY_X = 0;
   public static final int BODY_Y = 12;
   public static final int BODY_W = 64;
   public static final int BODY_H = 40;
   public static final int SLOT = 26;
   public static final int TOME_X = 4;
   public static final int SCROLL_X = 34;
   public static final int SLOT_Y = 19;
   public static final int GAP = 4;
   public static final int GLOW = 4;

   private RelicSlotsRules() {
   }

   public static RelicSlotsRules.Place place(int cols, int rows, int gs, int t, boolean indicatorLeft) {
      int reach = Math.max(22, indicatorLeft ? Math.ceilDiv(22 * gs, t) : 0) + 4;
      int barX = cols - 334 >> 1;
      int x = Math.max(2, barX - reach - 64);
      return new RelicSlotsRules.Place(x, rows - 6 - 55, barX + 46 - (x + 64));
   }

   @Nullable
   public static RelicSlotsRules.Slots slots(
      RelicView view, int step, @Nullable Integer sinceTome, @Nullable Integer sinceScroll, String tomeKey, String scrollKey
   ) {
      if (!view.any()) {
         return null;
      } else {
         RelicCatalog cat = RelicCatalog.get();
         RelicCatalog.Tome tome = cat.tome(view.equippedTome());
         RelicCatalog.Scroll scroll = cat.scroll(view.equippedScroll());
         return new RelicSlotsRules.Slots(
            one(view, "tome", tome, null, tomeKey, view.tomeLeft(), tome != null ? tome.cooldown() : 1.0, null, step, sinceTome),
            one(
               view,
               "scroll",
               null,
               scroll,
               scrollKey,
               view.scrollLeft(),
               cat.rules.scrollSlotCooldownSeconds(),
               scroll != null ? view.count(scroll.id()) : null,
               step,
               sinceScroll
            )
         );
      }
   }

   private static RelicSlotsRules.Slot one(
      RelicView view,
      String kind,
      @Nullable RelicCatalog.Tome tome,
      @Nullable RelicCatalog.Scroll scroll,
      String key,
      double left,
      double total,
      @Nullable Integer count,
      int step,
      @Nullable Integer since
   ) {
      String look = "ready";
      Double done = null;
      Integer seconds = null;
      int pulse = 0;
      boolean glow = false;
      if (tome == null && scroll == null) {
         look = "empty";
      } else if (kind.equals(view.casting())) {
         look = "casting";
         pulse = step % 4 < 2 ? 2 : 1;
      } else if (left > 0.0) {
         look = "cooling";
         done = Math.floor((1.0 - Math.min(1.0, left / total)) * 64.0) / 64.0;
         seconds = (int)Math.ceil(left);
      } else if (!kind.equals("scroll") || count != null && count > 0) {
         if (!view.held() && (view.casting() == null || view.casting().isEmpty())) {
            glow = since != null && since < 4;
         } else {
            look = "held";
         }
      } else {
         look = "spent";
      }

      return new RelicSlotsRules.Slot(kind, tome, scroll, BattleModeRules.compactKeyName(key), look, done, seconds, count, pulse, glow);
   }

   public record Place(int x, int y, int strap) {
   }

   public record Slot(
      String kind,
      @Nullable RelicCatalog.Tome tome,
      @Nullable RelicCatalog.Scroll scroll,
      String key,
      String look,
      @Nullable Double done,
      @Nullable Integer seconds,
      @Nullable Integer count,
      int pulse,
      boolean glow
   ) {
      public boolean hasRelic() {
         return this.tome != null || this.scroll != null;
      }

      @Nullable
      public String relicId() {
         return this.tome != null ? this.tome.id() : (this.scroll != null ? this.scroll.id() : null);
      }
   }

   public record Slots(RelicSlotsRules.Slot tome, RelicSlotsRules.Slot scroll) {
   }
}
