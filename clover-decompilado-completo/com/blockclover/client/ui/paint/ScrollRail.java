package com.blockclover.client.ui.paint;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record ScrollRail(int x, int y, int h, List<ScrollRail.Row> rows) {
   public static final int W = 3;
   public static final int MIN_THUMB = 12;

   private int bottom(int i) {
      return this.rows.get(i).top() + this.rows.get(i).h();
   }

   public int max() {
      int f = 0;

      while (f < this.rows.size() - 1 && this.bottom(this.rows.size() - 1) - this.rows.get(f).top() > this.h) {
         f++;
      }

      return f;
   }

   public int clamp(int first) {
      return Math.max(0, Math.min(first, this.max()));
   }

   public int end(int first) {
      int e = first;

      while (e < this.rows.size() && this.bottom(e) - this.rows.get(first).top() <= this.h) {
         e++;
      }

      return e;
   }

   public int shift(int first) {
      return this.rows.isEmpty() ? 0 : this.rows.get(first).top() - this.y;
   }

   public int reveal(int first, int index) {
      first = this.clamp(first);
      if (index < 0 || index >= this.rows.size()) {
         return first;
      } else if (index < first) {
         return index;
      } else {
         while (first < index && this.bottom(index) - this.rows.get(first).top() > this.h) {
            first++;
         }

         return first;
      }
   }

   @Nullable
   public int[] thumb(int first) {
      int max = this.max();
      if (max == 0) {
         return null;
      } else {
         int len = Math.max(12, (int)Math.round((double)this.h * (this.rows.size() - max) / this.rows.size()));
         return new int[]{(int)Math.round((double)(this.h - len) * this.clamp(first) / max), len};
      }
   }

   public int firstAt(int pointerY, int grab) {
      int[] t = this.thumb(0);
      return t == null ? 0 : this.clamp((int)Math.round((double)(pointerY - this.y - grab) * this.max() / (this.h - t[1])));
   }

   public void paint(CloverTexelSurface s, StatSheetPaint.Pal pal, int first) {
      int[] t = this.thumb(first);
      if (t != null) {
         s.rect(this.x, this.y, 3, this.h, CloverTexelSurface.shade(pal.band, -0.35));
         s.vline(this.x + 1, this.y + 1, this.h - 2, pal.goldDim.d());
         s.px(this.x + 1, this.y, pal.goldDim.b());
         s.px(this.x + 1, this.y + this.h - 1, pal.goldDim.b());
         int ty = this.y + t[0];
         int len = t[1];
         s.rect(this.x, ty, 3, len, pal.gold.b());
         s.vline(this.x, ty, len, pal.gold.l());
         s.vline(this.x + 2, ty, len, pal.gold.d());
         s.hline(this.x, ty, 3, pal.gold.hOrL());
         s.hline(this.x, ty + len - 1, 3, pal.gold.d());

         for (int k = -2; k <= 2; k += 2) {
            s.px(this.x + 1, ty + len / 2 + k, pal.gold.d());
         }
      }
   }

   public record Row(int top, int h) {
   }
}
