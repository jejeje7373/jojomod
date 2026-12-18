package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class NoelleNestMotion implements CloverMoveMotion {
   private static final NoelleNestMotion.Pool[] POOLS = new NoelleNestMotion.Pool[]{
      new NoelleNestMotion.Pool(0.5, -1, 1, new double[]{0.5755, 0.581, 0.5755}, new double[]{0.7035, 0.0071, -0.7107}, new double[]{-0.417, 0.8138, -0.4047}),
      new NoelleNestMotion.Pool(0.5, 1, 1, new double[]{-0.5755, 0.581, 0.5755}, new double[]{0.7035, -0.0071, 0.7107}, new double[]{0.417, 0.8138, -0.4047}),
      new NoelleNestMotion.Pool(0.5, -1, 1, new double[]{-0.5755, 0.581, -0.5755}, new double[]{-0.7106, -0.007, 0.7035}, new double[]{0.4047, 0.8138, 0.417}),
      new NoelleNestMotion.Pool(0.5, 1, 1, new double[]{0.5755, 0.581, -0.5755}, new double[]{-0.7106, 0.007, -0.7035}, new double[]{-0.4047, 0.8138, 0.417}),
      new NoelleNestMotion.Pool(0.23, 1, -1, new double[]{0.1798, 0.9837, 0.0}, new double[]{-0.0546, 0.01, -0.9985}, new double[]{-0.9822, 0.1795, 0.0555})
   };

   private static NoelleNestMotion.Track[] load() {
      InputStream stream = Objects.requireNonNull(NoelleNestMotion.class.getResourceAsStream("/assets/blockclover/water/nest_tracks.json"));

      try {
         NoelleNestMotion.Track[] var2;
         try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var2 = (NoelleNestMotion.Track[])new Gson().fromJson(reader, NoelleNestMotion.Track[].class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   @Override
   public double[] path(String name, double t, CloverMoveMotion.Context c) {
      double elapsed = c.start() + t - c.beat("release");
      if (name.startsWith("whirlJet")) {
         NoelleNestMotion.Pool pool = POOLS[Integer.parseInt(name.substring(8))];
         double arm = c.params().num("arm", 0.0);
         double rho = pool.radius * (0.03 + 0.97 * Math.pow(arm, 0.85));
         double angle = pool.spin * 2 * Math.PI * (2.4 * arm - elapsed / 16.0);
         double x = Math.cos(angle) * Math.sin(rho);
         double y = Math.sin(angle) * Math.sin(rho);
         double z = Math.cos(rho);
         double radius = 7.875 + c.params().num("crest", 0.0);
         double[] p = new double[3];

         for (int i = 0; i < 3; i++) {
            p[i] = radius * (pool.right[i] * x + pool.up[i] * y + pool.normal[i] * z);
         }

         double orbit = pool.orbit * 2 * Math.PI * elapsed / 38.0;
         double cos = Math.cos(orbit);
         double sin = Math.sin(orbit);
         return new double[]{cos * p[0] + sin * p[2], p[1] + 0.75, -sin * p[0] + cos * p[2]};
      } else {
         int index;
         if (name.equals("waterSource")) {
            index = (int)c.params().num("source", 0.0);
         } else {
            if (!name.startsWith("popSkin")) {
               throw new IllegalArgumentException("Unknown Sea Dragon’s Nest path " + name);
            }

            index = c.params().json().getAsJsonArray("ports").get(Integer.parseInt(name.substring(7))).getAsInt();
         }

         NoelleNestMotion.Track track = NoelleNestMotion.Baked.TRACKS[index];
         int k = (int)Math.round(elapsed) - track.from;
         return k >= 0 && k < track.points.length && track.points[k] != null ? (double[])track.points[k].clone() : null;
      }
   }

   private static final class Baked {
      static final NoelleNestMotion.Track[] TRACKS = NoelleNestMotion.load();
   }

   private record Pool(double radius, int spin, int orbit, double[] normal, double[] right, double[] up) {
   }

   private record Track(int from, double[][] points) {
   }
}
