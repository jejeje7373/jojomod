package com.blockclover.client.ui.relic;

import com.blockclover.appearance.CloverPng;
import com.blockclover.client.magic.vfx.CloverVfxModels;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4d;
import org.jspecify.annotations.Nullable;

final class RelicTomeRaster {
   static final double PPB = 112.0;
   static final double PITCH = 0.62;
   static final double SCALE = 1.5;
   private static final int COLS = 4;
   private static final int FRAMES = 4;
   private static final double GLOW_LUMA = 0.74;
   private static final int INK = 723208;
   private static final double LR = 1.0;
   private static final double LG = 0.7137254901960784;
   private static final double LB = 0.2823529411764706;
   private static final double[] SUN;
   private static final Map<String, RelicTomeRaster.Tome> TOMES = new HashMap<>();

   private RelicTomeRaster() {
   }

   @Nullable
   private static JsonObject json(String path) {
      try {
         JsonObject var2;
         try (InputStream in = RelicTomeRaster.class.getResourceAsStream(path)) {
            var2 = in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
         }

         return var2;
      } catch (Exception var6) {
         return null;
      }
   }

   @Nullable
   private static RelicTomeRaster.Tome tome(String id) {
      if (TOMES.containsKey(id)) {
         return TOMES.get(id);
      } else {
         RelicTomeRaster.Tome t = load(id);
         TOMES.put(id, t);
         return t;
      }
   }

   @Nullable
   private static RelicTomeRaster.Tome load(String id) {
      JsonObject geo = json("/assets/blockclover/geckolib/models/moves/_cast_source/" + id + ".geo.json");
      JsonObject anim = json("/assets/blockclover/geckolib/animations/moves/_cast_source/" + id + ".animation.json");

      CloverPng.Image img;
      try {
         label159: {
            Object quads;
            try (InputStream in = RelicTomeRaster.class.getResourceAsStream("/assets/blockclover/textures/moves/_cast_source/" + id + "_lit.png")) {
               if (geo != null && in != null) {
                  img = CloverPng.decode(in.readAllBytes());
                  break label159;
               }

               quads = null;
            }

            return (RelicTomeRaster.Tome)quads;
         }
      } catch (Exception var53) {
         return null;
      }

      CloverVfxModels.Model model = CloverVfxModels.Model.build(geo, anim);
      List<double[]> quads = new ArrayList<>();
      model.draw(
         "pedestal",
         0.0,
         new Matrix4d(),
         (xyz, st) -> quads.add(
            new double[]{
               xyz[0],
               xyz[1],
               xyz[2],
               st[0],
               st[1],
               xyz[3],
               xyz[4],
               xyz[5],
               st[2],
               st[3],
               xyz[6],
               xyz[7],
               xyz[8],
               st[4],
               st[5],
               xyz[9],
               xyz[10],
               xyz[11],
               st[6],
               st[7]
            }
         )
      );
      double k = 0.09375;
      double lo0 = 1.0E9;
      double lo1 = 1.0E9;
      double lo2 = 1.0E9;
      double hi0 = -1.0E9;
      double hi1 = -1.0E9;
      double hi2 = -1.0E9;

      for (double[] q : quads) {
         for (int c = 0; c < 4; c++) {
            lo0 = Math.min(lo0, q[c * 5] * k);
            hi0 = Math.max(hi0, q[c * 5] * k);
            lo1 = Math.min(lo1, q[c * 5 + 1] * k);
            hi1 = Math.max(hi1, q[c * 5 + 1] * k);
            lo2 = Math.min(lo2, q[c * 5 + 2] * k);
            hi2 = Math.max(hi2, q[c * 5 + 2] * k);
         }
      }

      double mx = (lo0 + hi0) / 2.0;
      double my = (lo1 + hi1) / 2.0;
      double mz = (lo2 + hi2) / 2.0;
      double[] tri = new double[quads.size() * 2 * 15];
      int n = 0;
      double reach = 0.0;

      for (double[] q : quads) {
         for (int[] corners : new int[][]{{0, 1, 2}, {0, 2, 3}}) {
            for (int c : corners) {
               double x = q[c * 5] * k - mx;
               double y = q[c * 5 + 1] * k - my;
               double z = q[c * 5 + 2] * k - mz;
               tri[n++] = x;
               tri[n++] = y;
               tri[n++] = z;
               tri[n++] = q[c * 5 + 3];
               tri[n++] = q[c * 5 + 4];
               reach = Math.max(reach, Math.sqrt(x * x + y * y + z * z));
            }
         }
      }

      double tip = Math.toRadians(20.0);

      try {
         tip = Math.toRadians(
            anim.getAsJsonObject("animations")
               .getAsJsonObject("pedestal")
               .getAsJsonObject("bones")
               .getAsJsonObject("tome")
               .getAsJsonObject("rotation")
               .getAsJsonObject("0.0")
               .getAsJsonArray("vector")
               .get(0)
               .getAsDouble()
         );
      } catch (RuntimeException var51) {
      }

      List<int[]> mips = new ArrayList<>();
      List<Integer> ws = new ArrayList<>();
      List<Integer> hs = new ArrayList<>();
      int[] cur = (int[])img.argb().clone();
      int w = img.width();
      int h = img.height();
      mips.add(cur);
      ws.add(w);
      hs.add(h);

      while (w > 1 && h > 1 && mips.size() < 6) {
         int nw = w / 2;
         int nh = h / 2;
         int[] next = new int[nw * nh];

         for (int j = 0; j < nh; j++) {
            for (int i = 0; i < nw; i++) {
               int a = 0;
               int r = 0;
               int g = 0;
               int b = 0;

               for (int dj = 0; dj < 2; dj++) {
                  for (int di = 0; di < 2; di++) {
                     int c = cur[(j * 2 + dj) * w + i * 2 + di];
                     a += c >>> 24;
                     r += c >> 16 & 0xFF;
                     g += c >> 8 & 0xFF;
                     b += c & 0xFF;
                  }
               }

               next[j * nw + i] = a / 4 << 24 | r / 4 << 16 | g / 4 << 8 | b / 4;
            }
         }

         cur = next;
         w = nw;
         h = nh;
         mips.add(next);
         ws.add(nw);
         hs.add(nh);
      }

      RelicTomeRaster.Tome t = new RelicTomeRaster.Tome(
         Arrays.copyOf(tri, n), mips, ws.stream().mapToInt(Integer::intValue).toArray(), hs.stream().mapToInt(Integer::intValue).toArray(), tip, 0.0, reach
      );
      double foot = 0.0;
      double[] v = new double[3];

      for (int i = 0; i < t.tri.length; i += 5) {
         view(t, i, 0.0, v);
         foot = Math.max(foot, -v[1]);
      }

      return new RelicTomeRaster.Tome(t.tri, mips, t.mipW, t.mipH, tip, foot, reach);
   }

   private static void view(RelicTomeRaster.Tome t, int i, double yaw, double[] out) {
      double x = t.tri[i];
      double y = t.tri[i + 1];
      double z = t.tri[i + 2];
      double c = Math.cos(t.tip);
      double s = Math.sin(t.tip);
      double y1 = y * c - z * s;
      double z1 = y * s + z * c;
      double cy = Math.cos(yaw);
      double sy = Math.sin(yaw);
      double x2 = x * cy + z1 * sy;
      double z2 = -x * sy + z1 * cy;
      double y3 = y1 * c + z2 * s;
      double z3 = -y1 * s + z2 * c;
      double cp = Math.cos(0.62);
      double sp = Math.sin(0.62);
      out[0] = x2;
      out[1] = y3 * cp - z3 * sp;
      out[2] = y3 * sp + z3 * cp;
   }

   static int[] box(RelicChoicePaint.TomeSlot slot) {
      RelicTomeRaster.Tome t = tome(slot.model());
      int r = (int)Math.ceil((t == null ? 0.5 : t.reach) * 112.0) + 3;
      int x0 = Math.max(slot.clip()[0], slot.cx() - r);
      int x1 = Math.min(slot.clip()[0] + slot.clip()[2], slot.cx() + r);
      int y0 = Math.max(slot.clip()[1], slot.base() - 2 * r);
      int y1 = Math.min(slot.clip()[1] + slot.clip()[3], slot.base() + 14);
      return new int[]{x0, y0, Math.max(1, x1 - x0), Math.max(1, y1 - y0)};
   }

   static void draw(int[] out, int[] box, int d, RelicChoicePaint.TomeSlot slot, double yaw) {
      Arrays.fill(out, 0);
      RelicTomeRaster.Tome t = tome(slot.model());
      if (t != null && !(slot.show() <= 0.0)) {
         int pw = box[2] * d;
         int ph = box[3] * d;
         float[] depth = new float[pw * ph];
         Arrays.fill(depth, Float.NEGATIVE_INFINITY);
         int[] colour = new int[pw * ph];
         boolean[] shape = new boolean[pw * ph];
         double frame = Math.max(0.0, Math.min(3.0, (slot.light() - 0.85) / 0.4 * 3.0));
         int f0 = (int)Math.floor(frame);
         int f1 = Math.min(f0 + 1, 3);
         double fk = frame - f0;
         double show = Math.min(1.0, slot.show());
         double dim = slot.dim() ? 0.55 : 0.0;
         double lk = slot.light();
         double ox = slot.cx() - box[0];
         double oy = slot.base() + slot.rise() - box[1];
         double[] a = new double[3];
         double[] b = new double[3];
         double[] c = new double[3];
         int frameW = t.mipW[0] / 4;
         int sheetH = t.mipH[0];

         for (int i = 0; i < t.tri.length; i += 15) {
            view(t, i, yaw, a);
            view(t, i + 5, yaw, b);
            view(t, i + 10, yaw, c);
            double ax = (ox + a[0] * 112.0) * d;
            double ay = (oy - (t.foot + a[1]) * 112.0) * d;
            double bx = (ox + b[0] * 112.0) * d;
            double by = (oy - (t.foot + b[1]) * 112.0) * d;
            double cx = (ox + c[0] * 112.0) * d;
            double cy = (oy - (t.foot + c[1]) * 112.0) * d;
            double area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
            if (!(Math.abs(area) < 1.0E-9)) {
               double ux = b[0] - a[0];
               double uy = b[1] - a[1];
               double uz = b[2] - a[2];
               double vx = c[0] - a[0];
               double vy = c[1] - a[1];
               double vz = c[2] - a[2];
               double nx = uy * vz - uz * vy;
               double ny = uz * vx - ux * vz;
               double nz = ux * vy - uy * vx;
               double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
               if (!(nl < 1.0E-12)) {
                  if (nz < 0.0) {
                     nl = -nl;
                  }

                  nx /= nl;
                  ny /= nl;
                  nz /= nl;
                  double lum = Math.max(0.0, nx * SUN[0] + ny * SUN[1] + nz * SUN[2]);
                  double tone = lum > 0.8 ? 1.07 : (lum > 0.55 ? 1.0 : (lum > 0.3 ? 0.8 : 0.62));
                  double rim = 0.09 * lk * (1.0 - Math.abs(nz));
                  double ua = t.tri[i + 3] * frameW;
                  double va = t.tri[i + 4] * sheetH;
                  double ub = t.tri[i + 8] * frameW;
                  double vb = t.tri[i + 9] * sheetH;
                  double uc = t.tri[i + 13] * frameW;
                  double vc = t.tri[i + 14] * sheetH;
                  double tArea = Math.abs((ub - ua) * (vc - va) - (vb - va) * (uc - ua));
                  int level = 0;
                  if (tArea > 0.0) {
                     double lambda = 0.5 * Math.log(tArea / Math.abs(area)) / Math.log(2.0);
                     level = lambda > 0.5 ? Math.min(t.mips.size() - 1, (int)Math.ceil(lambda + 0.5) - 1) : 0;
                  }

                  int[] tex = t.mips.get(level);
                  int tw = t.mipW[level];
                  int th = t.mipH[level];
                  int x0 = Math.max(0, (int)Math.floor(Math.min(ax, Math.min(bx, cx))));
                  int x1 = Math.min(pw - 1, (int)Math.ceil(Math.max(ax, Math.max(bx, cx))));
                  int y0 = Math.max(0, (int)Math.floor(Math.min(ay, Math.min(by, cy))));
                  int y1 = Math.min(ph - 1, (int)Math.ceil(Math.max(ay, Math.max(by, cy))));

                  for (int py = y0; py <= y1; py++) {
                     for (int px = x0; px <= x1; px++) {
                        double sx = px + 0.5;
                        double sy = py + 0.5;
                        double w0 = ((bx - sx) * (cy - sy) - (by - sy) * (cx - sx)) / area;
                        double w1 = ((cx - sx) * (ay - sy) - (cy - sy) * (ax - sx)) / area;
                        double w2 = 1.0 - w0 - w1;
                        if (!(w0 < 0.0) && !(w1 < 0.0) && !(w2 < 0.0)) {
                           double u = w0 * t.tri[i + 3] + w1 * t.tri[i + 8] + w2 * t.tri[i + 13];
                           double v = w0 * t.tri[i + 4] + w1 * t.tri[i + 9] + w2 * t.tri[i + 14];
                           int tv = Math.max(0, Math.min(th - 1, (int)Math.floor(v * th)));
                           int t0 = tex[tv * tw + Math.max(0, Math.min(tw - 1, (int)Math.floor((u + f0) / 4.0 * tw)))];
                           if (t0 >>> 24 >= 128) {
                              int p = py * pw + px;
                              shape[p] = true;
                              double z = w0 * a[2] + w1 * b[2] + w2 * c[2];
                              if (!(z <= depth[p])) {
                                 depth[p] = (float)z;
                                 int t1 = tex[tv * tw + Math.max(0, Math.min(tw - 1, (int)Math.floor((u + f1) / 4.0 * tw)))];
                                 double r = mixc(t0 >> 16, t1 >> 16, fk);
                                 double g = mixc(t0 >> 8, t1 >> 8, fk);
                                 double bl = mixc(t0, t1, fk);
                                 double hot = r * 0.299 + g * 0.587 + bl * 0.114 >= 0.74 ? Math.min(frame, 1.0) : 0.0;
                                 double warm = 0.22 * lk;
                                 double lr = r * tone * (1.0 + 0.1499999999999999 * warm) + 1.0 * rim;
                                 double lg = g * tone * (1.0 + -0.1792156862745099 * warm) + 0.7137254901960784 * rim;
                                 double lb = bl * tone * (1.0 + -0.6752941176470588 * warm) + 0.2823529411764706 * rim;
                                 colour[p] = rgb(
                                    fin(11, lr + (r - lr) * hot, show, dim),
                                    fin(2825, lg + (g - lg) * hot, show, dim),
                                    fin(723208, lb + (bl - lb) * hot, show, dim)
                                 );
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         if (slot.seat() && slot.show() >= 1.0) {
            int[][][] passes = new int[][][]{{{0, 2}, {1, 2}, {-1, 2}}, {{0, 2}, {0, 3}}};
            int[] count = new int[pw * ph];

            for (int[][] pass : passes) {
               boolean[] hit = new boolean[pw * ph];

               for (int[] sft : pass) {
                  shift(shape, hit, pw, ph, sft[0] * d, sft[1] * d);
               }

               for (int p = 0; p < hit.length; p++) {
                  if (hit[p]) {
                     count[p]++;
                  }
               }
            }

            for (int pxx = 0; pxx < count.length; pxx++) {
               if (count[pxx] > 0) {
                  out[pxx] = (int)Math.round((1.0 - Math.pow(0.65, count[pxx])) * 255.0) << 24 | 723208;
               }
            }
         }

         boolean[] line = new boolean[pw * ph];

         for (int[] sft : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            shift(shape, line, pw, ph, sft[0] * d, sft[1] * d);
         }

         for (int pxxx = 0; pxxx < line.length; pxxx++) {
            if (line[pxxx]) {
               out[pxxx] = -16054008;
            }
         }

         for (int pxxxx = 0; pxxxx < colour.length; pxxxx++) {
            if (depth[pxxxx] != Float.NEGATIVE_INFINITY) {
               out[pxxxx] = 0xFF000000 | colour[pxxxx];
            }
         }
      }
   }

   private static void shift(boolean[] from, boolean[] to, int w, int h, int dx, int dy) {
      for (int y = 0; y < h; y++) {
         int sy = y - dy;
         if (sy >= 0 && sy < h) {
            for (int x = 0; x < w; x++) {
               int sx = x - dx;
               if (sx >= 0 && sx < w && from[sy * w + sx]) {
                  to[y * w + x] = true;
               }
            }
         }
      }
   }

   private static double mixc(int a, int b, double k) {
      return ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * k) / 255.0;
   }

   private static int fin(int ink, double lit, double show, double dim) {
      double i = (ink & 0xFF) / 255.0;
      double o = i + (lit - i) * show;
      o += (i - o) * dim;
      return (int)Math.round(Math.max(0.0, Math.min(1.0, o)) * 255.0);
   }

   private static int rgb(int r, int g, int b) {
      return r << 16 | g << 8 | b;
   }

   static {
      double x = -0.45;
      double y = 0.55;
      double z = 0.7;
      double n = Math.sqrt(x * x + y * y + z * z);
      SUN = new double[]{x / n, y / n, z / n};
   }

   private record Tome(double[] tri, List<int[]> mips, int[] mipW, int[] mipH, double tip, double foot, double reach) {
   }
}
