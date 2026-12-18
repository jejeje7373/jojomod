package com.blockclover.appearance;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PlayerPortraitRasterizer {
   public static final int PORTRAIT_PX = 32;
   public static final int MIN_PX = 8;
   public static final int MAX_PX = 64;
   private static final int SS = 2;
   private static final double LIGHT_X;
   private static final double LIGHT_Y;
   private static final double LIGHT_Z;
   private static final Set<String> TALL_HEADPIECES = Set.of("drouot_hat", "vanessa_hat", "dorothy_hat", "william_mask", "warden_mask");
   private static final Map<String, Integer> FALLBACK_SKIN = Map.of(
      "fair", 16044732, "light", 15251604, "warm", 14262646, "tan", 12748636, "brown", 9395002, "deep", 6043684
   );
   private static final Map<String, Integer> FALLBACK_HAIR = Map.ofEntries(
      Map.entry("black", 1973542),
      Map.entry("ash", 12368565),
      Map.entry("silver", 13949152),
      Map.entry("blonde", 14201944),
      Map.entry("brown", 7029795),
      Map.entry("sandy", 13149292),
      Map.entry("grey", 9211284),
      Map.entry("navy", 2504026),
      Map.entry("rose_pink", 14187160),
      Map.entry("glacier_blue", 8171736),
      Map.entry("strawberry_gold", 14195816),
      Map.entry("moss_green", 6061128),
      Map.entry("magna_duotone", 2761768)
   );
   private static final Map<String, Integer> FALLBACK_EYE = Map.ofEntries(
      Map.entry("green", 3902538),
      Map.entry("jade", 3055726),
      Map.entry("amber", 13930028),
      Map.entry("blue", 3829444),
      Map.entry("violet", 8145592),
      Map.entry("brown", 6044708),
      Map.entry("teal", 3115660),
      Map.entry("grey", 8028812),
      Map.entry("charcoal", 3290684),
      Map.entry("hazel_gold", 12095552),
      Map.entry("mauve", 9461904)
   );
   private static final String[] SILHOUETTE = new String[]{"..HHHH..", ".HHHHHH.", ".HSSSSH.", ".SESSEH.", ".SSSSSS.", "..SSSS..", ".OOOOOO.", "OOOOOOOO"};

   private PlayerPortraitRasterizer() {
   }

   public static boolean hasTallHeadwear(Map<String, String> record) {
      String rm = record.getOrDefault("raceMark", "none");
      String hp = record.getOrDefault("headpiece", "none");
      return rm.startsWith("devil_horns_tall") || rm.startsWith("witch_hat") || TALL_HEADPIECES.contains(hp);
   }

   public static int[] rasterize(CharacterStyle style, CloverAppearance appearance, CloverLookComposer.Source source) {
      return rasterize(style, appearance, source, 32);
   }

   public static int[] rasterize(CharacterStyle style, CloverAppearance appearance, CloverLookComposer.Source source, int px) {
      int outPx = Math.clamp((long)px, 8, 64);
      int ssW = outPx * 2;
      CloverAppearance effective = CloverAppearanceRules.effective(appearance);
      Map<String, String> record = effective.choices();
      boolean tall = hasTallHeadwear(record);
      double span = tall ? 17.6 : 13.6;
      double centerY = tall ? 30.8 : 28.2;
      double minY = centerY - span * 0.55;
      List<CharacterStyle.TextureDef> defs = style.textures(record, appearance.shopCut());
      float[] color = new float[ssW * ssW * 4];
      float[] depth = new float[ssW * ssW];
      Arrays.fill(depth, 1.0E9F);
      List<PlayerPortraitRasterizer.TranslucentTri> translucent = new ArrayList<>();

      for (CharacterStyle.TextureDef def : defs) {
         CharacterStyle.TextureDef level0 = new CharacterStyle.TextureDef(def.id(), def.geo(), def.layers(), def.density(), 0);
         CloverLookComposer.Texture tex = CloverLookComposer.compose(style, level0, record, source);
         if (!tex.failed()) {
            CloverGeoMesh.Mesh mesh;
            try {
               mesh = CloverGeoMesh.build(source.json(tex.geo()));
            } catch (RuntimeException | IOException var25) {
               continue;
            }

            rasterizeMesh(mesh, tex.argb(), tex.width(), tex.height(), ssW, span, centerY, minY, color, depth, translucent);
         }
      }

      for (PlayerPortraitRasterizer.TranslucentTri t : translucent) {
         rasterTri(
            t.x0, t.y0, t.z0, t.u0, t.v0, t.x1, t.y1, t.z1, t.u1, t.v1, t.x2, t.y2, t.z2, t.u2, t.v2, t.shade, t.argb, t.tw, t.th, ssW, 1, color, depth, null
         );
      }

      return finishImage(color, outPx, ssW);
   }

   public static int[] placeholder(PlayerPortraitKey portraitKey) {
      return placeholder(portraitKey, 32);
   }

   public static int[] placeholder(PlayerPortraitKey portraitKey, int px) {
      int outPx = Math.clamp((long)px, 8, 64);
      CloverAppearance look = PlayerPortraitKey.unpack(portraitKey);
      int skin = FALLBACK_SKIN.getOrDefault(look.get("skinTone"), 15251604);
      int hair = FALLBACK_HAIR.getOrDefault(look.get("hairColor"), 2759956);
      int eye = FALLBACK_EYE.getOrDefault(look.get("eyeColor"), 3107642);
      int outfit = 2958384;
      int[] out = new int[outPx * outPx];

      for (int y = 0; y < outPx; y++) {
         int sy = y * 8 / outPx;
         String row = SILHOUETTE[sy];

         for (int x = 0; x < outPx; x++) {
            char ch = row.charAt(x * 8 / outPx);

            int rgb = switch (ch) {
               case 'E' -> eye;
               case 'H' -> hair;
               case 'O' -> outfit;
               case 'S' -> skin;
               default -> wellRgb(x, y, outPx);
            };
            out[y * outPx + x] = 0xFF000000 | rgb;
         }
      }

      return out;
   }

   private static void rasterizeMesh(
      CloverGeoMesh.Mesh mesh,
      int[] argb,
      int tw,
      int th,
      int ssW,
      double span,
      double centerY,
      double minY,
      float[] color,
      float[] depth,
      List<PlayerPortraitRasterizer.TranslucentTri> translucent
   ) {
      double[] sx = new double[4];
      double[] sy = new double[4];
      double[] sz = new double[4];

      for (CloverGeoMesh.Cube cube : mesh.cubes()) {
         for (CloverGeoMesh.Quad quad : cube.quads()) {
            double[] p = quad.pos();
            double maxY = -1.0E9;

            for (int i = 0; i < 4; i++) {
               double sceneX = -p[i * 3];
               double sceneY = 24.0 - p[i * 3 + 1];
               double sceneZ = p[i * 3 + 2];
               if (sceneY > maxY) {
                  maxY = sceneY;
               }

               sx[i] = (0.5 - sceneX / span) * ssW;
               sy[i] = (0.5 - (sceneY - centerY) / span) * ssW;
               sz[i] = sceneZ;
            }

            if (!(maxY < minY)) {
               double nx = -quad.normal(0, 0);
               double ny = -quad.normal(0, 1);
               double nz = quad.normal(0, 2);
               double nLen = Math.sqrt(nx * nx + ny * ny + nz * nz);
               if (nLen > 1.0E-6) {
                  nx /= nLen;
                  ny /= nLen;
                  nz /= nLen;
               }

               double ndl = Math.abs(nx * LIGHT_X + ny * LIGHT_Y + nz * LIGHT_Z);
               float shade = (float)(0.78 + 0.24 * ndl);
               double[] uv = quad.uv();
               rasterTri(
                  sx[0],
                  sy[0],
                  sz[0],
                  uv[0],
                  uv[1],
                  sx[1],
                  sy[1],
                  sz[1],
                  uv[2],
                  uv[3],
                  sx[2],
                  sy[2],
                  sz[2],
                  uv[4],
                  uv[5],
                  shade,
                  argb,
                  tw,
                  th,
                  ssW,
                  0,
                  color,
                  depth,
                  translucent
               );
               rasterTri(
                  sx[0],
                  sy[0],
                  sz[0],
                  uv[0],
                  uv[1],
                  sx[2],
                  sy[2],
                  sz[2],
                  uv[4],
                  uv[5],
                  sx[3],
                  sy[3],
                  sz[3],
                  uv[6],
                  uv[7],
                  shade,
                  argb,
                  tw,
                  th,
                  ssW,
                  0,
                  color,
                  depth,
                  translucent
               );
            }
         }
      }
   }

   private static void rasterTri(
      double x0,
      double y0,
      double z0,
      double u0,
      double v0,
      double x1,
      double y1,
      double z1,
      double u1,
      double v1,
      double x2,
      double y2,
      double z2,
      double u2,
      double v2,
      float shade,
      int[] argb,
      int tw,
      int th,
      int ssW,
      int pass,
      float[] color,
      float[] depth,
      List<PlayerPortraitRasterizer.TranslucentTri> translucent
   ) {
      double area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
      if (!(Math.abs(area) < 1.0E-4)) {
         int minPx = Math.max(0, (int)Math.floor(Math.min(x0, Math.min(x1, x2))));
         int maxPx = Math.min(ssW - 1, (int)Math.ceil(Math.max(x0, Math.max(x1, x2))));
         int minPy = Math.max(0, (int)Math.floor(Math.min(y0, Math.min(y1, y2))));
         int maxPy = Math.min(ssW - 1, (int)Math.ceil(Math.max(y0, Math.max(y1, y2))));
         if (minPx <= maxPx && minPy <= maxPy) {
            double invA = 1.0 / area;
            boolean sawTranslucent = false;

            for (int py = minPy; py <= maxPy; py++) {
               double cy = py + 0.5;

               for (int px = minPx; px <= maxPx; px++) {
                  double cx = px + 0.5;
                  double w0 = ((x1 - cx) * (y2 - cy) - (x2 - cx) * (y1 - cy)) * invA;
                  double w1 = ((x2 - cx) * (y0 - cy) - (x0 - cx) * (y2 - cy)) * invA;
                  double w2 = 1.0 - w0 - w1;
                  if (!(w0 < -1.0E-4) && !(w1 < -1.0E-4) && !(w2 < -1.0E-4)) {
                     float z = (float)(w0 * z0 + w1 * z1 + w2 * z2);
                     int idx = py * ssW + px;
                     if (pass == 0 ? !(z >= depth[idx] + 1.0E-4F) : !(z >= depth[idx])) {
                        double u = w0 * u0 + w1 * u1 + w2 * u2;
                        double v = w0 * v0 + w1 * v1 + w2 * v2;
                        int tx = Math.clamp((long)((int)Math.floor(u * tw)), 0, tw - 1);
                        int ty = Math.clamp((long)((int)Math.floor(v * th)), 0, th - 1);
                        int pxArgb = argb[ty * tw + tx];
                        int a = pxArgb >>> 24;
                        if (a >= 16) {
                           if (pass == 0 && a < 235) {
                              sawTranslucent = true;
                           } else if (pass != 1 || a < 235) {
                              float r = Math.min(255.0F, (pxArgb >>> 16 & 0xFF) * shade);
                              float g = Math.min(255.0F, (pxArgb >>> 8 & 0xFF) * shade);
                              float b = Math.min(255.0F, (pxArgb & 0xFF) * shade);
                              int ci = idx * 4;
                              if (pass == 0) {
                                 depth[idx] = z;
                                 color[ci] = r;
                                 color[ci + 1] = g;
                                 color[ci + 2] = b;
                                 color[ci + 3] = 255.0F;
                              } else {
                                 float sa = a / 255.0F;
                                 float da = color[ci + 3] / 255.0F;
                                 float outA = sa + da * (1.0F - sa);
                                 if (outA > 0.0F) {
                                    color[ci] = (r * sa + color[ci] * da * (1.0F - sa)) / outA;
                                    color[ci + 1] = (g * sa + color[ci + 1] * da * (1.0F - sa)) / outA;
                                    color[ci + 2] = (b * sa + color[ci + 2] * da * (1.0F - sa)) / outA;
                                    color[ci + 3] = outA * 255.0F;
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }

            if (pass == 0 && sawTranslucent && translucent != null) {
               translucent.add(new PlayerPortraitRasterizer.TranslucentTri(x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2, shade, argb, tw, th));
            }
         }
      }
   }

   private static int[] finishImage(float[] color, int outPx, int ssW) {
      float[] fg = new float[outPx * outPx * 4];

      for (int y = 0; y < outPx; y++) {
         for (int x = 0; x < outPx; x++) {
            float r = 0.0F;
            float g = 0.0F;
            float b = 0.0F;
            float a = 0.0F;

            for (int dy = 0; dy < 2; dy++) {
               for (int dx = 0; dx < 2; dx++) {
                  int ci = ((y * 2 + dy) * ssW + x * 2 + dx) * 4;
                  float sa = color[ci + 3] / 255.0F;
                  r += color[ci] * sa;
                  g += color[ci + 1] * sa;
                  b += color[ci + 2] * sa;
                  a += sa;
               }
            }

            int o = (y * outPx + x) * 4;
            float outA = a / 4.0F;
            if (outA > 0.01F) {
               fg[o] = r / a;
               fg[o + 1] = g / a;
               fg[o + 2] = b / a;
               fg[o + 3] = outA;
            }
         }
      }

      int[] out = new int[outPx * outPx];

      for (int y = 0; y < outPx; y++) {
         for (int x = 0; x < outPx; x++) {
            double dx = (x + 0.5) / outPx - 0.5;
            double dy = (y + 0.5) / outPx - 0.44;
            double d = Math.min(1.0, Math.hypot(dx, dy) * 1.45);
            double br = 39.0 - d * 17.0;
            double bg = 56.0 - d * 23.0;
            double bb = 40.0 - d * 15.0;
            int o = (y * outPx + x) * 4;
            float fa = fg[o + 3];
            if (fa < 0.5F) {
               float adj = 0.0F;
               if (x > 0) {
                  adj = Math.max(adj, fg[(y * outPx + x - 1) * 4 + 3]);
               }

               if (x + 1 < outPx) {
                  adj = Math.max(adj, fg[(y * outPx + x + 1) * 4 + 3]);
               }

               if (y > 0) {
                  adj = Math.max(adj, fg[((y - 1) * outPx + x) * 4 + 3]);
               }

               if (y + 1 < outPx) {
                  adj = Math.max(adj, fg[((y + 1) * outPx + x) * 4 + 3]);
               }

               if (adj > 0.45F) {
                  double k = Math.min(1.0, (double)adj) * 0.72;
                  br = br * (1.0 - k) + 18.0 * k;
                  bg = bg * (1.0 - k) + 13.0 * k;
                  bb = bb * (1.0 - k) + 11.0 * k;
               }
            }

            int r = Math.clamp((long)((int)Math.round(fg[o] * fa + br * (1.0 - fa))), 0, 255);
            int g = Math.clamp((long)((int)Math.round(fg[o + 1] * fa + bg * (1.0 - fa))), 0, 255);
            int b = Math.clamp((long)((int)Math.round(fg[o + 2] * fa + bb * (1.0 - fa))), 0, 255);
            out[y * outPx + x] = 0xFF000000 | r << 16 | g << 8 | b;
         }
      }

      return out;
   }

   private static int wellRgb(int x, int y, int outPx) {
      double dx = (x + 0.5) / outPx - 0.5;
      double dy = (y + 0.5) / outPx - 0.44;
      double d = Math.min(1.0, Math.hypot(dx, dy) * 1.45);
      int r = Math.clamp((long)((int)Math.round(39.0 - d * 17.0)), 0, 255);
      int g = Math.clamp((long)((int)Math.round(56.0 - d * 23.0)), 0, 255);
      int b = Math.clamp((long)((int)Math.round(40.0 - d * 15.0)), 0, 255);
      return r << 16 | g << 8 | b;
   }

   static {
      double lx = -0.22;
      double ly = 0.36;
      double lz = -0.906;
      double len = Math.sqrt(lx * lx + ly * ly + lz * lz);
      LIGHT_X = lx / len;
      LIGHT_Y = ly / len;
      LIGHT_Z = lz / len;
   }

   private record TranslucentTri(
      double x0,
      double y0,
      double z0,
      double u0,
      double v0,
      double x1,
      double y1,
      double z1,
      double u1,
      double v1,
      double x2,
      double y2,
      double z2,
      double u2,
      double v2,
      float shade,
      int[] argb,
      int tw,
      int th
   ) {
   }
}
