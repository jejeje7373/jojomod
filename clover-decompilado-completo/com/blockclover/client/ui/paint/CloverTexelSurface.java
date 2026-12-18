package com.blockclover.client.ui.paint;

import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class CloverTexelSurface {
   public final int w;
   public final int h;
   public final int[] data;
   @Nullable
   private int[] clip;

   public CloverTexelSurface(int w, int h) {
      this.w = w;
      this.h = h;
      this.data = new int[w * h];
   }

   public static double hash01(int x, int y, int seed) {
      int h = x * 374761393 + y * 668265263 + seed * Integer.MAX_VALUE;
      h = (h ^ h >>> 13) * 1274126177;
      h ^= h >>> 16;
      return (h & 4294967295L) / 4.2949673E9F;
   }

   public static int mix(int a, int b, double t) {
      int ar = a >> 16 & 0xFF;
      int ag = a >> 8 & 0xFF;
      int ab = a & 0xFF;
      int br = b >> 16 & 0xFF;
      int bg = b >> 8 & 0xFF;
      int bb = b & 0xFF;
      return (int)Math.round(ar + (br - ar) * t) << 16 | (int)Math.round(ag + (bg - ag) * t) << 8 | (int)Math.round(ab + (bb - ab) * t);
   }

   public static int shade(int c, double k) {
      return k >= 0.0 ? mix(c, 16777215, k) : mix(c, 0, -k);
   }

   public boolean inside(int x, int y) {
      if (x >= 0 && y >= 0 && x < this.w && y < this.h) {
         int[] c = this.clip;
         return c == null || x >= c[0] && y >= c[1] && x < c[2] && y < c[3];
      } else {
         return false;
      }
   }

   public void setClip(int x, int y, int cw, int ch) {
      this.clip = new int[]{x, y, x + cw, y + ch};
   }

   public void clearClip() {
      this.clip = null;
   }

   public void px(int x, int y, int c) {
      if (this.inside(x, y)) {
         this.data[y * this.w + x] = 0xFF000000 | c & 16777215;
      }
   }

   public int get(int x, int y) {
      return x >= 0 && y >= 0 && x < this.w && y < this.h ? this.data[y * this.w + x] & 16777215 : 0;
   }

   public void blend(int x, int y, int c, double a) {
      if (!(a <= 0.0) && this.inside(x, y)) {
         this.px(x, y, a >= 1.0 ? c : mix(this.get(x, y), c, a));
      }
   }

   public void rect(int x, int y, int rw, int rh, int c) {
      for (int j = y; j < y + rh; j++) {
         for (int i = x; i < x + rw; i++) {
            this.px(i, j, c);
         }
      }
   }

   public void tint(int x, int y, int rw, int rh, int c, double a) {
      for (int j = y; j < y + rh; j++) {
         for (int i = x; i < x + rw; i++) {
            this.blend(i, j, c, a);
         }
      }
   }

   public void hline(int x, int y, int lw, int c) {
      for (int i = x; i < x + lw; i++) {
         this.px(i, y, c);
      }
   }

   public void vline(int x, int y, int lh, int c) {
      for (int j = y; j < y + lh; j++) {
         this.px(x, j, c);
      }
   }

   public void sprite(int x, int y, String[] rows, Map<Character, Integer> palette) {
      for (int j = 0; j < rows.length; j++) {
         String row = rows[j];

         for (int i = 0; i < row.length(); i++) {
            char ch = row.charAt(i);
            if (ch != '.' && ch != ' ') {
               Integer c = palette.get(ch);
               if (c != null) {
                  this.px(x + i, y + j, c);
               }
            }
         }
      }
   }

   public void dither(int x, int y, int dw, int dh, int c, double coverage, int seed) {
      this.dither(x, y, dw, dh, c, (i, j) -> coverage, seed);
   }

   public void dither(int x, int y, int dw, int dh, int c, CloverTexelSurface.Coverage coverage, int seed) {
      for (int j = 0; j < dh; j++) {
         for (int i = 0; i < dw; i++) {
            double a = coverage.at(i, j);
            if (a > 0.0 && hash01(x + i, y + j, seed) < a) {
               this.px(x + i, y + j, c);
            }
         }
      }
   }

   static String clean(String text) {
      StringBuilder out = new StringBuilder(text.length());

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         out.append((c < ' ' || c > '~') && c != 8217 ? '?' : c);
      }

      return out.toString();
   }

   public static int measure(String text, String face, @Nullable Integer tracking, int scale) {
      CloverFaces.Face f = CloverFaces.face(face);
      int tr = tracking != null ? tracking : f.tracking();
      String s = clean(text);
      int w = 0;

      for (int i = 0; i < s.length(); i++) {
         w += f.glyph(s.charAt(i)).w() + (i < s.length() - 1 ? tr : 0);
      }

      return w * scale;
   }

   public static int measure(String text, CloverTexelSurface.Text o) {
      return measure(text, o.face(), o.tracking(), o.scale());
   }

   public static int capOf(String face, int scale) {
      return CloverFaces.face(face).cap() * scale;
   }

   public static int inkHeight(String text, CloverTexelSurface.Text o, boolean shadow) {
      return inkHeight(text, o.face(), o.scale(), shadow);
   }

   public static int inkHeight(String text, String face, int scale, boolean shadow) {
      CloverFaces.Face f = CloverFaces.face(face);
      String s = clean(text);
      int bottom = 0;

      for (int idx = 0; idx < s.length(); idx++) {
         String[] rows = f.glyph(s.charAt(idx)).rows();

         for (int i = rows.length - 1; i >= bottom; i--) {
            if (rows[i].indexOf(35) >= 0) {
               bottom = i + 1;
               break;
            }
         }
      }

      return (bottom + (shadow && bottom > 0 ? 1 : 0)) * scale;
   }

   public int type(String text, int x, int y, CloverTexelSurface.Text o) {
      String s = clean(text);
      CloverFaces.Face f = CloverFaces.face(o.face());
      int tr = o.tracking() != null ? o.tracking() : f.tracking();
      int scale = o.scale();
      if (o.maxWidth() != null) {
         while (s.length() > 1 && measure(s, o.face(), tr, scale) > o.maxWidth()) {
            s = s.substring(0, s.length() - 2) + ".";
         }
      }

      int width = measure(s, o.face(), tr, scale);

      int left = switch (o.align()) {
         case LEFT -> x;
         case CENTRE -> (int)Math.round(x - width / 2.0);
         case RIGHT -> x - width;
      };
      if (o.shadow() != null) {
         this.draw(f, s, left + scale, y + scale, tr, scale, o.shadow());
      }

      this.draw(f, s, left, y, tr, scale, o.colour());
      return width;
   }

   private void draw(CloverFaces.Face f, String s, int left, int y, int tr, int scale, int c) {
      int cx = left;

      for (int i = 0; i < s.length(); i++) {
         CloverFaces.Glyph g = f.glyph(s.charAt(i));

         for (int j = 0; j < g.rows().length; j++) {
            String row = g.rows()[j];

            for (int k = 0; k < row.length(); k++) {
               if (row.charAt(k) == '#') {
                  if (scale == 1) {
                     this.px(cx + k, y + j, c);
                  } else {
                     this.rect(cx + k * scale, y + j * scale, scale, scale, c);
                  }
               }
            }
         }

         cx += (g.w() + tr) * scale;
      }
   }

   public static enum Align {
      LEFT,
      CENTRE,
      RIGHT;
   }

   @FunctionalInterface
   public interface Coverage {
      double at(int var1, int var2);
   }

   public record Text(
      String face, int colour, @Nullable Integer tracking, int scale, CloverTexelSurface.Align align, @Nullable Integer shadow, @Nullable Integer maxWidth
   ) {
      public static CloverTexelSurface.Text of(String face) {
         return new CloverTexelSurface.Text(face, 16777215, null, 1, CloverTexelSurface.Align.LEFT, null, null);
      }

      public CloverTexelSurface.Text colour(int c) {
         return new CloverTexelSurface.Text(this.face, c, this.tracking, this.scale, this.align, this.shadow, this.maxWidth);
      }

      public CloverTexelSurface.Text tracking(@Nullable Integer t) {
         return new CloverTexelSurface.Text(this.face, this.colour, t, this.scale, this.align, this.shadow, this.maxWidth);
      }

      public CloverTexelSurface.Text scale(int s) {
         return new CloverTexelSurface.Text(this.face, this.colour, this.tracking, s, this.align, this.shadow, this.maxWidth);
      }

      public CloverTexelSurface.Text align(CloverTexelSurface.Align a) {
         return new CloverTexelSurface.Text(this.face, this.colour, this.tracking, this.scale, a, this.shadow, this.maxWidth);
      }

      public CloverTexelSurface.Text shadow(@Nullable Integer c) {
         return new CloverTexelSurface.Text(this.face, this.colour, this.tracking, this.scale, this.align, c, this.maxWidth);
      }

      public CloverTexelSurface.Text maxWidth(@Nullable Integer w) {
         return new CloverTexelSurface.Text(this.face, this.colour, this.tracking, this.scale, this.align, this.shadow, w);
      }
   }
}
