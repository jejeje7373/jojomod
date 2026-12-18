package com.blockclover.client.stats;

import java.util.List;

public final class SocialNameplateRules {
   public static final int STANDING_INK = -1;
   public static final int DISCRETE_INK = -2130706433;
   public static final float DEFAULT_PLATE_OPACITY = 0.25F;

   private SocialNameplateRules() {
   }

   public static int ink(boolean discrete, boolean occluded) {
      return !discrete && !occluded ? -1 : -2130706433;
   }

   public static int plateColor(float backgroundOpacity) {
      if (Float.isFinite(backgroundOpacity) && !(backgroundOpacity <= 0.0F)) {
         float clamped = Math.min(1.0F, backgroundOpacity);
         return Math.round(clamped * 255.0F) << 24;
      } else {
         return 0;
      }
   }

   public static float pixelScale(int guiScale) {
      return guiScale > 0 ? 1.0F / guiScale : 0.0F;
   }

   public static int plateLeft(int textWidth) {
      return -textWidth / 2 - 1;
   }

   public static int plateRight(int textWidth) {
      return -textWidth / 2 + textWidth;
   }

   public static SocialNameplateRules.Layout layout(
      int lineHeight, int labelStep, int scoreStep, int nameWidth, int labelWidth, int scoreWidth, boolean hasName, boolean hasLabel, boolean hasScore
   ) {
      return layout(lineHeight, labelStep, scoreStep, nameWidth, labelWidth, scoreWidth, hasName, hasLabel, hasScore, false, 0, 0, 0);
   }

   public static SocialNameplateRules.Layout layout(
      int lineHeight,
      int labelStep,
      int scoreStep,
      int nameWidth,
      int labelWidth,
      int scoreWidth,
      boolean hasName,
      boolean hasLabel,
      boolean hasScore,
      boolean hasBar,
      int barWidth,
      int barRowStep,
      int barGapAbove
   ) {
      int cursorY = 0;
      int scoreY = 0;
      if (hasScore) {
         scoreY = cursorY - lineHeight;
         cursorY -= scoreStep;
      }

      int barY = cursorY - (barRowStep - barGapAbove);
      int nameY = 0;
      if (hasName) {
         nameY = cursorY - lineHeight;
      }

      int labelY = hasName && hasLabel ? nameY - labelStep : 0;
      int maxWidth = 0;
      if (hasScore) {
         maxWidth = Math.max(maxWidth, scoreWidth + 2);
      }

      if (hasBar) {
         maxWidth = Math.max(maxWidth, barWidth);
      }

      if (hasName) {
         maxWidth = Math.max(maxWidth, nameWidth + 2);
         if (hasLabel) {
            maxWidth = Math.max(maxWidth, labelWidth);
         }
      }

      int rows = (hasScore ? scoreStep : 0) + (hasName ? lineHeight + 1 : 0) + (hasName && hasLabel ? labelStep : 0);
      return new SocialNameplateRules.Layout(maxWidth, rows, scoreY, nameY, labelY, barY);
   }

   public static int totalHeightPx(int rows, int unit, int liftPx) {
      return rows * unit + Math.max(0, liftPx);
   }

   public static boolean shouldRefreshSight(boolean everyTick, boolean hasCached, long tick, long cachedTick) {
      return !hasCached || tick < cachedTick || tick - cachedTick >= (everyTick ? 1 : 4);
   }

   public static double release(double previous, int unit, double dt, boolean continuous) {
      return !continuous ? 0.0 : Math.max(0.0, previous - Math.min(8.0, Math.max(0.0, dt) * 120.0) * unit);
   }

   public static double motion(double previous, double travel, double dt) {
      return dt <= 0.0 ? previous : Math.clamp(Math.max(travel / dt, previous - 10.0 * dt), 0.0, 3.0);
   }

   public static float priority(int natural, int unit, double previous, double blocksPerSecond) {
      return (float)(natural - previous + Math.min(1.0, blocksPerSecond / 3.0) * 30.0 * unit);
   }

   public static void reserve(List<SocialNameplateRules.Rect> occupied, SocialNameplateRules.Rect rect) {
      int lo = 0;
      int hi = occupied.size();

      while (lo < hi) {
         int mid = lo + hi >>> 1;
         if (occupied.get(mid).bottom() >= rect.bottom()) {
            lo = mid + 1;
         } else {
            hi = mid;
         }
      }

      occupied.add(lo, rect);
   }

   public static int place(int x, int span, int natural, int rows, int unit, float speed, int desired, List<SocialNameplateRules.Rect> occupied) {
      int bottom = Math.min(natural, desired);

      for (int i = 0; i < occupied.size(); i++) {
         SocialNameplateRules.Rect rect = occupied.get(i);
         if (bottom > rect.top()) {
            int margin = Math.abs(speed - rect.speed()) > 50.0F ? (rect.bottom() - rect.top()) / 8 : 0;
            if (bottom - rows < rect.bottom() + margin) {
               int gap = Math.max(rect.left() - x - span, x - span - rect.right());
               if (gap <= 0) {
                  bottom = rect.top() - unit;
               } else {
                  float relative = x < rect.left() ? speed - rect.speed() : rect.speed() - speed;
                  if (!(relative < 1.0F) && !(gap >= relative * 0.24F)) {
                     int room = Math.round((desired - rect.top() + unit) * gap / (0.24F * relative));
                     bottom = Math.min(bottom, rect.top() - unit + room);
                  }
               }
            }
         }
      }

      return bottom;
   }

   public static int resolveOverlapBottom(int x, int span, int bottom, int rows, int unit, List<SocialNameplateRules.Rect> occupied) {
      return place(x, span, bottom, rows, unit, 0.0F, bottom, occupied);
   }

   public record Layout(int maxWidth, int rows, int scoreY, int nameY, int labelY, int barY) {
   }

   public record Rect(int left, int top, int right, int bottom, float speed) {
      public Rect(int left, int top, int right, int bottom) {
         this(left, top, right, bottom, 0.0F);
      }
   }
}
