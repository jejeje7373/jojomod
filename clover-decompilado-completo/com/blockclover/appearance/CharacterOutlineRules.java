package com.blockclover.appearance;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class CharacterOutlineRules {
   public static final int MAX_RADIUS = 8;
   public static final int MAX_WIDTH = 7;
   public static final double DEFAULT_PX = 1.0;
   public static final double DEFAULT_MIN_GAP_PX = 0.6;
   public static final double SLOPE = 2.0;

   private CharacterOutlineRules() {
   }

   public static double lineWidth(double px, double height) {
      return Math.min(7.0, Math.max(0.0, px * height / 1080.0));
   }

   public static double[] ink(double red, double green, double blue) {
      double peak = Math.max(red, Math.max(green, blue));
      double saturation = (peak - Math.min(red, Math.min(green, blue))) / Math.max(peak, 1.0E-5);
      double t = Math.clamp((saturation - 0.04) / 0.16, 0.0, 1.0);
      double chromatic = t * t * (3.0 - 2.0 * t);
      double scale = Math.min(0.3, 0.36 * peak) / Math.max(peak, 1.0E-5);
      return new double[]{
         Math.max(0.0, peak - (peak - red) * 1.22) * scale * (0.82 + 0.18 * chromatic),
         Math.max(0.0, peak - (peak - green) * 1.22) * scale * (0.89 + 0.11 * chromatic),
         Math.max(0.0, peak - (peak - blue) * 1.22) * scale
      };
   }

   public static double footprint(double z, CharacterOutlineRules.View view) {
      return view.ortho() ? 2.0 * view.sy() / view.h() : 2.0 * view.sy() * z / view.h();
   }

   public static double linearDepth(double d, double near, double far, boolean ortho) {
      if (d >= 1.0) {
         return Double.POSITIVE_INFINITY;
      } else if (ortho) {
         return near + d * (far - near);
      } else {
         double z = d * 2.0 - 1.0;
         return 2.0 * near * far / (far + near - z * (far - near));
      }
   }

   public static double[] viewPosition(double x, double y, double z, CharacterOutlineRules.View view) {
      double nx = (x + 0.5) / view.w() * 2.0 - 1.0;
      double ny = (y + 0.5) / view.h() * 2.0 - 1.0;
      return view.ortho() ? new double[]{nx * view.sx(), ny * view.sy(), -z} : new double[]{nx * view.sx() * z, ny * view.sy() * z, -z};
   }

   private static double[] sub(double[] a, double[] b) {
      return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
   }

   private static double dot(double[] a, double[] b) {
      return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
   }

   private static double[] cross(double[] a, double[] b) {
      return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
   }

   private static double[] normalize(double[] a) {
      double l = Math.hypot(Math.hypot(a[0], a[1]), a[2]);
      if (l == 0.0) {
         l = 1.0;
      }

      return new double[]{a[0] / l, a[1] / l, a[2] / l};
   }

   @Nullable
   static Object[] surfaceNeighbour(double[] c, @Nullable double[] a1, @Nullable double[] a2, @Nullable double[] b1, @Nullable double[] b2) {
      if (a1 == null && b1 == null) {
         return null;
      } else if (a1 == null) {
         return new Object[]{b1, 1};
      } else if (b1 == null) {
         return new Object[]{a1, -1};
      } else {
         double ea = a2 != null ? Math.abs(2.0 * a1[2] - a2[2] - c[2]) : Math.abs(a1[2] - c[2]);
         double eb = b2 != null ? Math.abs(2.0 * b1[2] - b2[2] - c[2]) : Math.abs(b1[2] - c[2]);
         return ea <= eb ? new Object[]{a1, -1} : new Object[]{b1, 1};
      }
   }

   public static double[] normalAt(double[] c, double[][] x, double[][] y, boolean ortho) {
      double[] toCamera = ortho ? new double[]{0.0, 0.0, 1.0} : normalize(new double[]{-c[0], -c[1], -c[2]});
      Object[] px = surfaceNeighbour(c, x[0], x[1], x[2], x[3]);
      Object[] py = surfaceNeighbour(c, y[0], y[1], y[2], y[3]);
      if (px != null && py != null) {
         double[] tx = scale(sub((double[])px[0], c), (Integer)px[1]);
         double[] ty = scale(sub((double[])py[0], c), (Integer)py[1]);
         double[] n = normalize(cross(tx, ty));
         if (dot(n, toCamera) < 0.0) {
            n = new double[]{-n[0], -n[1], -n[2]};
         }

         return n;
      } else {
         return toCamera;
      }
   }

   private static double[] scale(double[] v, int s) {
      return new double[]{v[0] * s, v[1] * s, v[2] * s};
   }

   public static List<int[]> offsetsWithin(double width) {
      List<int[]> out = new ArrayList<>();
      int r = (int)Math.min(8.0, Math.ceil(width + 1.0));

      for (int dy = -r; dy <= r; dy++) {
         for (int dx = -r; dx <= r; dx++) {
            if ((dx != 0 || dy != 0) && Math.hypot(dx, dy) < width + 1.0) {
               out.add(new int[]{dx, dy});
            }
         }
      }

      return out;
   }

   public static double lineCoverage(
      @Nullable double[] c, @Nullable double[] n, List<CharacterOutlineRules.Neighbour> neighbours, double minGap, double fp, double width
   ) {
      double cover = 0.0;

      for (CharacterOutlineRules.Neighbour s : neighbours) {
         if (s.q() != null && !(s.d() >= width + 1.0) && (c == null || dot(n, sub(s.q(), c)) > Math.max(minGap, 2.0 * s.d() * fp))) {
            cover = Math.max(cover, Math.min(1.0, Math.max(0.0, width + 1.0 - s.d())));
         }
      }

      return cover;
   }

   public static double[] edgeCoverage(double[] depth, int w, int h, CharacterOutlineRules.View view, double width, double minGap) {
      List<int[]> ring = offsetsWithin(width);
      double[] out = new double[w * h];

      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            double[] c = pos(depth, w, h, x, y, view);
            double[] n = c == null
               ? null
               : normalAt(
                  c,
                  new double[][]{
                     pos(depth, w, h, x - 1, y, view), pos(depth, w, h, x - 2, y, view), pos(depth, w, h, x + 1, y, view), pos(depth, w, h, x + 2, y, view)
                  },
                  new double[][]{
                     pos(depth, w, h, x, y - 1, view), pos(depth, w, h, x, y - 2, view), pos(depth, w, h, x, y + 1, view), pos(depth, w, h, x, y + 2, view)
                  },
                  view.ortho()
               );
            double fp = c == null ? 0.0 : footprint(-c[2], view);
            List<CharacterOutlineRules.Neighbour> neighbours = new ArrayList<>(ring.size());

            for (int[] o : ring) {
               neighbours.add(new CharacterOutlineRules.Neighbour(pos(depth, w, h, x + o[0], y + o[1], view), Math.hypot(o[0], o[1])));
            }

            out[y * w + x] = lineCoverage(c, n, neighbours, minGap, fp, width);
         }
      }

      return out;
   }

   @Nullable
   private static double[] pos(double[] depth, int w, int h, int x, int y, CharacterOutlineRules.View view) {
      return x >= 0 && y >= 0 && x < w && y < h && Double.isFinite(depth[y * w + x]) ? viewPosition(x, y, depth[y * w + x], view) : null;
   }

   public record Neighbour(@Nullable double[] q, double d) {
   }

   public record View(int w, int h, boolean ortho, double sx, double sy) {
   }
}
