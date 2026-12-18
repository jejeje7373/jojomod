package com.blockclover.client.ui.raceroll;

import java.util.ArrayList;
import java.util.List;

public final class RingLabelRules {
   private static final double TAU = Math.PI * 2;
   private static final double LABEL_POLE = 0.2;
   private static final int LABEL_MIN_OFF = 4;
   private static final int LABEL_MOVED = 4;

   private RingLabelRules() {
   }

   public static RingLabelRules.Label[] ringLabels(double[] mids, int[] widths, RingLabelRules.Ring g) {
      int hh = g.h() >> 1;
      int pitch = g.h() + g.gap();
      RingLabelRules.Label[] out = new RingLabelRules.Label[mids.length];
      List<RingLabelRules.Spot> spots = new ArrayList<>();

      for (int k = 0; k < mids.length; k++) {
         spots.add(new RingLabelRules.Spot(k, mids[k], g));
      }

      int lo = g.y0() + hh;
      int hi = g.y1() - (g.h() - hh);

      for (boolean top : new boolean[]{true, false}) {
         RingLabelRules.Spot best = null;

         for (RingLabelRules.Spot p : spots) {
            if (Math.abs(p.sn) < 0.2 && p.cs > 0.0 == top && (best == null || Math.abs(p.sn) < Math.abs(best.sn))) {
               best = p;
            }
         }

         if (best != null) {
            int w = widths[best.k];
            int x = best.px - (w >> 1);
            if (best.py >= lo && best.py <= hi && x >= g.x0() && x + w <= g.x1()) {
               out[best.k] = new RingLabelRules.Label(x, best.py, 0, false);
               if (top) {
                  lo = best.py + pitch;
               } else {
                  hi = best.py - pitch;
               }
            } else {
               int lean = 0;

               for (RingLabelRules.Spot px : spots) {
                  if (px != best) {
                     lean += px.side;
                  }
               }

               if (lean != 0) {
                  best.side = lean > 0 ? -1 : 1;
               }
            }
         }
      }

      for (int side : new int[]{1, -1}) {
         List<RingLabelRules.Spot> col = new ArrayList<>();

         for (RingLabelRules.Spot pxx : spots) {
            if (out[pxx.k] == null && pxx.side == side) {
               col.add(pxx);
            }
         }

         col.sort((a, b) -> Double.compare(b.cs, a.cs));
         int step = col.size() > 1 ? Math.max(0, Math.min(pitch, Math.floorDiv(hi - lo, col.size() - 1))) : pitch;
         List<int[]> blocks = new ArrayList<>();

         for (int i = 0; i < col.size(); i++) {
            int[] b = new int[]{i, 1, col.get(i).py};

            while (!blocks.isEmpty() && at(blocks.getLast(), lo, hi, step) + ((int[])blocks.getLast())[1] * step > at(b, lo, hi, step)) {
               int[] a = blocks.removeLast();
               b = new int[]{a[0], a[1] + b[1], a[2] + b[2] - b[1] * a[1] * step};
            }

            blocks.add(b);
         }

         for (int[] b : blocks) {
            for (int j = 0; j < b[1]; j++) {
               RingLabelRules.Spot pxxx = col.get(b[0] + j);
               int y = at(b, lo, hi, step) + j * step;
               int w = widths[pxxx.k];
               int dy = y - g.cy();
               int off = Math.max(4, y == pxxx.py ? Math.abs(pxxx.px - g.cx()) : (int)Math.floor(Math.sqrt(Math.max(0.0, g.r() * g.r() - dy * dy)) + 0.5));
               int x = side > 0 ? g.cx() + off : g.cx() - off - w;
               out[pxxx.k] = new RingLabelRules.Label(Math.max(g.x0(), Math.min(g.x1() - w, x)), y, side, Math.abs(y - pxxx.py) > 4);
            }
         }
      }

      return out;
   }

   private static int at(int[] b, int lo, int hi, int step) {
      return Math.max(lo, Math.min(hi - (b[1] - 1) * step, (int)Math.floor((double)b[2] / b[1] + 0.5)));
   }

   public record Label(int x, int y, int side, boolean moved) {
   }

   public record Ring(int cx, int cy, double r, int h, int gap, int x0, int y0, int x1, int y1) {
   }

   private static final class Spot {
      final int k;
      final double sn;
      final double cs;
      final int px;
      final int py;
      int side;

      Spot(int k, double mid, RingLabelRules.Ring g) {
         this.k = k;
         this.sn = StrictMath.sin(mid * (Math.PI * 2));
         this.cs = StrictMath.cos(mid * (Math.PI * 2));
         this.side = this.sn >= 0.0 ? 1 : -1;
         this.px = (int)Math.round(g.cx() + this.sn * g.r());
         this.py = (int)Math.round(g.cy() - this.cs * g.r());
      }
   }
}
