package com.blockclover.client.world;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;

public final class DropGlintMotion {
   public static final int BEAM = 0;
   public static final int STAR = 1;
   public static final int RING = 2;
   public static final int FLOATS_PER_QUAD = 68;
   public static final int MAX_QUADS = 3;
   private static final float[] CORNERS = new float[]{-1.0F, 1.0F, 1.0F, 1.0F, 1.0F, -1.0F, -1.0F, -1.0F};

   private DropGlintMotion() {
   }

   public static float[] tint(DropGlintMotion.Config cfg, String item) {
      int hex = Integer.parseInt(cfg.tints.getOrDefault(item, cfg.tints.get("default")), 16);
      return new float[]{(hex >> 16 & 0xFF) / 255.0F, (hex >> 8 & 0xFF) / 255.0F, (hex & 0xFF) / 255.0F};
   }

   public static double scale(DropGlintMotion.Config cfg, double dist) {
      return Math.min(cfg.farScale, Math.max(1.0, dist / cfg.farFrom));
   }

   public static double gain(DropGlintMotion.Config cfg, double light) {
      return cfg.nightGain + (1.0 - cfg.nightGain) * Math.min(1.0, Math.max(0.0, light));
   }

   public static double seed(int id) {
      return (id * -1640531535 >>> 8 & 65535) / 65536.0;
   }

   public static double shaderTime(double now) {
      return now - Math.floor(now / 4096.0) * 4096.0;
   }

   public static void pieces(DropGlintMotion.Config cfg, double sinceLand, double dist, DropGlintMotion.Sink sink) {
      double s = scale(cfg, dist);
      double u = sinceLand < 0.0 ? 0.0 : Math.min(1.0, sinceLand / cfg.landTicks);
      double flash = sinceLand < 0.0 ? 0.0 : 1.0 - u;
      if (sinceLand >= 0.0) {
         double e = 1.0 - (1.0 - u) * (1.0 - u) * (1.0 - u);
         double height = cfg.beamFlashHeight + (cfg.beamHeight - cfg.beamFlashHeight) * e;
         if (u < 1.0) {
            sink.piece(2, cfg.ringLift, cfg.ringRadius * s, cfg.ringRadius * s, u);
         }

         sink.piece(0, 0.0, cfg.beamHalfWidth * s, height * s / 2.0, flash);
      }

      sink.piece(1, cfg.starLift * s, cfg.starHalf * s, cfg.starHalf * s, flash);
   }

   public static int write(
      DropGlintMotion.Config cfg,
      float[] out,
      int at,
      double x,
      double y,
      double z,
      double sinceLand,
      double now,
      int id,
      float[] rgb,
      double light,
      double fade
   ) {
      double dist = Math.sqrt(x * x + y * y + z * z);
      float s = (float)scale(cfg, dist);
      float g = (float)gain(cfg, light);
      float sd = (float)seed(id);
      float time = (float)shaderTime(now);
      int[] next = new int[]{at};
      pieces(cfg, sinceLand, dist, (kind, lift, halfW, halfH, own) -> {
         int i = next[0];

         for (int corner = 0; corner < 4; corner++) {
            out[i++] = (float)x;
            out[i++] = (float)(y + lift);
            out[i++] = (float)z;
            out[i++] = CORNERS[corner * 2];
            out[i++] = CORNERS[corner * 2 + 1];
            out[i++] = (float)halfW;
            out[i++] = (float)halfH;
            out[i++] = (float)own;
            out[i++] = kind;
            out[i++] = sd;
            out[i++] = time;
            out[i++] = s;
            out[i++] = g;
            out[i++] = rgb[0];
            out[i++] = rgb[1];
            out[i++] = rgb[2];
            out[i++] = (float)fade;
         }

         next[0] = i;
      });
      return next[0];
   }

   public record Config(
      double landTicks,
      double starHalf,
      double starLift,
      double beamHalfWidth,
      double beamHeight,
      double beamFlashHeight,
      double ringRadius,
      double ringLift,
      double farFrom,
      double farScale,
      double hide,
      double nightGain,
      Map<String, String> tints
   ) {
      public static DropGlintMotion.Config load() {
         try {
            DropGlintMotion.Config var1;
            try (Reader in = new InputStreamReader(
                  Objects.requireNonNull(DropGlintMotion.class.getResourceAsStream("/assets/blockclover/vfx/drop_glint.json")), StandardCharsets.UTF_8
               )) {
               var1 = (DropGlintMotion.Config)new Gson().fromJson(in, DropGlintMotion.Config.class);
            }

            return var1;
         } catch (IOException var5) {
            throw new UncheckedIOException(var5);
         }
      }
   }

   public interface Sink {
      void piece(int var1, double var2, double var4, double var6, double var8);
   }
}
