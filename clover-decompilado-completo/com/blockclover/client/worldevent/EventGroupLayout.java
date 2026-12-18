package com.blockclover.client.worldevent;

final class EventGroupLayout {
   private final EventGroupLayout.Reserved storyGuide;
   private final double[] xs = new double[24];
   private final double[] ys = new double[24];
   private final int[] icons = new int[24];
   private int size;
   private int cols;
   private int rows;
   private int noticeRight;
   private int noticeBottom;

   EventGroupLayout(EventGroupLayout.Reserved storyGuide) {
      this.storyGuide = storyGuide;
   }

   void reset(int cols, int rows, int noticeRight, int noticeBottom) {
      this.size = 0;
      this.cols = cols;
      this.rows = rows;
      this.noticeRight = noticeRight;
      this.noticeBottom = noticeBottom;
   }

   double x(int index) {
      return this.xs[index];
   }

   double y(int index) {
      return this.ys[index];
   }

   int icon(int index) {
      return this.icons[index];
   }

   int place(double x, double y, double w, boolean arrived) {
      if (this.size >= this.xs.length) {
         return -1;
      } else {
         double px = (0.5 + 0.5 * x / w) * this.cols;
         double py = (0.5 - 0.5 * y / w) * this.rows;
         int icon = 0;
         if (w <= 0.05 || px < 12.0 || px > this.cols - 12) {
            icon = x < 0.0 ? 4 : 2;
            px = x < 0.0 ? 12.0 : this.cols - 12;
            py = this.rows / 2.0;
         } else if (!(py < 24.0) && !(py > this.rows - 72)) {
            py -= 10.0;
         } else {
            icon = py < 24.0 ? 1 : 3;
            py = py < 24.0 ? 24.0 : this.rows - 72;
         }

         if (arrived && icon != 0) {
            return -1;
         } else {
            if (px < this.noticeRight + 10) {
               py = Math.max(py, (double)(this.noticeBottom + 10));
            }

            if (px > this.cols - 240) {
               py = Math.max(py, this.rows * 0.45);
            }

            if (Math.abs(px - this.cols / 2.0) < 24.0 && Math.abs(py - this.rows / 2.0) < 24.0) {
               py = this.rows / 2.0 - 24.0;
            }

            for (int col = 0; col < 6; col++) {
               double cx = px + col * (px < this.cols / 2.0 ? 16 : -16);

               for (int step = 0; step < 25; step++) {
                  double cy = py + (step % 2 == 1 ? 1 : -1) * ((step + 1) / 2) * 16;
                  if (this.clear(cx, cy)) {
                     this.xs[this.size] = cx;
                     this.ys[this.size] = cy;
                     this.icons[this.size] = icon;
                     return this.size++;
                  }
               }
            }

            return -1;
         }
      }
   }

   private boolean clear(double x, double y) {
      if (!(y < 12.0)
         && !(y > this.rows - 64)
         && (!(x < this.noticeRight + 10) || !(y < this.noticeBottom + 10))
         && (!(x > this.cols - 240) || !(y < this.rows * 0.45))
         && (!(Math.abs(x - this.cols / 2.0) < 24.0) || !(Math.abs(y - this.rows / 2.0) < 24.0))
         && !this.storyGuide.overlaps(x, y)) {
         for (int i = 0; i < this.size; i++) {
            if (Math.abs(x - this.xs[i]) < 16.0 && Math.abs(y - this.ys[i]) < 16.0) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   @FunctionalInterface
   interface Reserved {
      boolean overlaps(double var1, double var3);
   }
}
