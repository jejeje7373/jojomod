package com.blockclover.magic;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

public final class CloverSampledPaths {
   private static final Map<String, Map<CloverSampledPaths.Key, CloverSampledPaths.Curve>> CURVES = new ConcurrentHashMap<>();
   public static final CloverMoveMotion MOTION = (fn, t, ctx) -> sample(ctx.def().id(), ctx.layer(), fn, t + ctx.start(), ctx.env().firstPerson());

   private CloverSampledPaths() {
   }

   public static double[] sample(String move, int layer, String fn, double tick, boolean first) {
      CloverSampledPaths.Curve curve = CURVES.computeIfAbsent(move, CloverSampledPaths::read).get(new CloverSampledPaths.Key(layer, first, fn));
      return curve == null ? null : curve.at(tick);
   }

   public static void preload(String id) {
      CURVES.computeIfAbsent(id, CloverSampledPaths::read);
   }

   private static Map<CloverSampledPaths.Key, CloverSampledPaths.Curve> read(String id) {
      InputStream stream = CloverSampledPaths.class.getResourceAsStream("/assets/blockclover/moves/paths/" + id + ".bin.gz");
      if (stream == null) {
         throw new IllegalStateException("Missing motion paths for " + id);
      } else {
         try {
            HashMap var15;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream)))) {
               if (in.readInt() != 1) {
                  throw new IOException("Unsupported path version");
               }

               int tracks = in.readInt();
               HashMap<CloverSampledPaths.Key, CloverSampledPaths.Curve> curves = new HashMap<>(tracks);

               for (int t = 0; t < tracks; t++) {
                  CloverSampledPaths.Key key = new CloverSampledPaths.Key(in.readShort(), in.readBoolean(), in.readUTF());
                  int n = in.readInt();
                  double[] times = new double[n];
                  float[] positions = new float[3 * n];

                  for (int j = 0; j < n; j++) {
                     times[j] = in.readDouble();

                     for (int c = 0; c < 3; c++) {
                        positions[3 * j + c] = in.readFloat();
                     }
                  }

                  curves.put(key, new CloverSampledPaths.Curve(times, positions));
               }

               var15 = curves;
            }

            return var15;
         } catch (IOException var14) {
            throw new IllegalStateException("Invalid motion paths for " + id, var14);
         }
      }
   }

   private record Curve(double[] times, float[] coords) {
      double[] at(double tick) {
         int i = Arrays.binarySearch(this.times, tick);
         if (i >= 0) {
            return this.point(i);
         } else {
            int hi = -i - 1;
            int lo = hi - 1;
            if (hi < this.times.length && this.times[hi] - tick < 1.0E-7) {
               return this.point(hi);
            } else if (lo >= 0 && tick - this.times[lo] < 1.0E-7) {
               return this.point(lo);
            } else if (lo < 0 || hi >= this.times.length) {
               return null;
            } else if (Float.isNaN(this.coords[lo * 3])) {
               return null;
            } else {
               double[] v = this.point(lo);
               if (!Float.isNaN(this.coords[hi * 3])) {
                  double w = (tick - this.times[lo]) / (this.times[hi] - this.times[lo]);

                  for (int c = 0; c < 3; c++) {
                     v[c] += (this.coords[3 * hi + c] - v[c]) * w;
                  }
               }

               return v;
            }
         }
      }

      private double[] point(int i) {
         int p = i * 3;
         return Float.isNaN(this.coords[p]) ? null : new double[]{this.coords[p], this.coords[p + 1], this.coords[p + 2]};
      }
   }

   private record Key(int layer, boolean first, String fn) {
   }
}
