package com.blockclover.client.party;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class PartyFramesLayout {
   public static final int FRAME_W = 134;
   public static final int FRAME_H = 29;
   public static final int FRAME_STEP = 32;
   public static final int MAX_VISIBLE = 7;
   public static final int FRAME_GAP = 4;
   public static final int COL_GAP = 4;
   public static final int EDGE_MARGIN = 6;
   public static final int BOTTOM_MARGIN = 10;

   private PartyFramesLayout() {
   }

   private static boolean rectsOverlap(int ax, int ay, int aw, int ah, PartyFramesLayout.Rect b) {
      return ax < b.x() + b.w() && ax + aw > b.x() && ay < b.y() + b.h() && ay + ah > b.y();
   }

   public static PartyFramesLayout.Layout compute(
      int cols,
      int rows,
      int count,
      @Nullable PartyFramesLayout.Rect quest,
      int effectsTop,
      @Nullable PartyFramesLayout.Rect minimap,
      @Nullable PartyFramesLayout.BossBounds boss,
      int leftClear
   ) {
      if (count <= 0) {
         return PartyFramesLayout.Layout.EMPTY;
      } else {
         int right = cols - 6;
         int floor = rows - 10;
         int colX = right - 134;
         int top = quest != null ? quest.bottom() + 4 : Math.max(6, effectsTop);
         if (boss != null && colX < boss.right() + 4) {
            top = Math.max(top, boss.bottom() + 4);
         }

         if (minimap != null && minimap.right() > colX && minimap.x() < right && minimap.bottom() > top && minimap.y() < floor) {
            int below = Math.max(top, minimap.bottom() + 4);
            if (floor - below >= 29) {
               top = below;
            } else {
               int altX = minimap.x() - 4 - 134;
               if (altX >= leftClear) {
                  colX = altX;
                  top = Math.max(6, effectsTop);
                  if (boss != null && altX < boss.right() + 4) {
                     top = Math.max(top, boss.bottom() + 4);
                  }
               } else {
                  top = below;
               }
            }
         }

         int gapBetween = 3;
         int availH = Math.max(0, floor - top);
         int perCol = Math.min(7, (availH + gapBetween) / 32);
         if (perCol < 1) {
            top = Math.max(6, floor - 29);
            perCol = 1;
         }

         int want = Math.min(count, 7);
         List<PartyFramesLayout.Slot> slots = new ArrayList<>(want);
         int col0Count = Math.min(want, perCol);
         int col2X = colX - 134 - 4;
         boolean canTwoCols = want > perCol
            && col2X >= leftClear
            && (boss == null || col2X >= boss.right() + 4 || top >= boss.bottom() + 4)
            && (minimap == null || !rectsOverlap(col2X, top, 134, perCol * 32, minimap));

         for (int i = 0; i < col0Count; i++) {
            slots.add(new PartyFramesLayout.Slot(colX, top + i * 32, i));
         }

         if (canTwoCols) {
            int extra = Math.min(want - col0Count, perCol);

            for (int i = 0; i < extra; i++) {
               slots.add(new PartyFramesLayout.Slot(col2X, top + i * 32, col0Count + i));
            }
         }

         PartyFramesLayout.More more = null;
         if (count > slots.size()) {
            int moreY = top + col0Count * 32;
            if (moreY + 8 > floor) {
               if (col0Count <= 1) {
                  if (!slots.isEmpty()) {
                     int liftedY = Math.max(6, floor - 8 - 32);
                     PartyFramesLayout.Slot s0 = slots.get(0);
                     slots.set(0, new PartyFramesLayout.Slot(s0.x(), liftedY, s0.index()));
                     moreY = liftedY + 32;
                  }
               } else {
                  int dropIdx = col0Count - 1;
                  slots.remove(dropIdx);
                  col0Count--;

                  for (int i = 0; i < slots.size(); i++) {
                     PartyFramesLayout.Slot s = slots.get(i);
                     if (s.index() > dropIdx) {
                        slots.set(i, new PartyFramesLayout.Slot(s.x(), s.y(), s.index() - 1));
                     }
                  }

                  moreY = top + col0Count * 32;
               }
            }

            more = new PartyFramesLayout.More(count - slots.size(), colX + 134 - 4, Math.min(moreY, floor - 8));
         }

         int minX = Integer.MAX_VALUE;
         int minY = Integer.MAX_VALUE;
         int maxX = Integer.MIN_VALUE;
         int maxY = Integer.MIN_VALUE;

         for (PartyFramesLayout.Slot sl : slots) {
            minX = Math.min(minX, sl.x());
            minY = Math.min(minY, sl.y());
            maxX = Math.max(maxX, sl.x() + 134);
            maxY = Math.max(maxY, sl.y() + 29);
         }

         if (more != null) {
            maxY = Math.max(maxY, more.y() + 8);
         }

         return new PartyFramesLayout.Layout(slots, more, new PartyFramesLayout.Rect(minX, minY, maxX - minX, maxY - minY));
      }
   }

   public record BossBounds(int left, int right, int bottom) {
   }

   public record Layout(List<PartyFramesLayout.Slot> slots, @Nullable PartyFramesLayout.More more, @Nullable PartyFramesLayout.Rect bounds) {
      public static final PartyFramesLayout.Layout EMPTY = new PartyFramesLayout.Layout(List.of(), null, null);

      public Layout(List<PartyFramesLayout.Slot> slots, @Nullable PartyFramesLayout.More more, @Nullable PartyFramesLayout.Rect bounds) {
         slots = List.copyOf(slots);
         this.slots = slots;
         this.more = more;
         this.bounds = bounds;
      }
   }

   public record More(int count, int x, int y) {
   }

   public record Rect(int x, int y, int w, int h) {
      public int right() {
         return this.x + this.w;
      }

      public int bottom() {
         return this.y + this.h;
      }
   }

   public record Slot(int x, int y, int index) {
   }
}
