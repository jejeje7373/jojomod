package com.blockclover.client.qa.scenario;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D.Float;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;
import org.joml.Vector4f;

final class FarmAuraPixels {
   private FarmAuraPixels() {
   }

   static FarmAuraPixels.Measurement measure(Path directory, String view, FarmAuraPixels.Pose pose) throws IOException {
      BufferedImage base = image(directory, view, "scene");
      int w = base.getWidth();
      int h = base.getHeight();
      int[] scene = base.getRGB(0, 0, w, h, null, 0, w);
      int[] tool = image(directory, view, "tool").getRGB(0, 0, w, h, null, 0, w);
      int[] lit = image(directory, view, "aura").getRGB(0, 0, w, h, null, 0, w);
      boolean[] solid = new boolean[scene.length];
      boolean[] glow = new boolean[scene.length];
      int mesh = 0;
      int vapour = 0;
      int left = w;
      int right = 0;
      int top = h;
      int bottom = 0;
      long sx = 0L;
      long sy = 0L;

      for (int i = 0; i < scene.length; i++) {
         if (solid[i] = difference(scene[i], tool[i]) >= 3) {
            int x = i % w;
            int y = i / w;
            mesh++;
            sx += x;
            sy += y;
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
         }

         if (glow[i] = difference(tool[i], lit[i]) >= 5) {
            vapour++;
         }
      }

      int edge = 0;
      int litEdge = 0;
      int flat = 0;
      int alternating = 0;
      int[] offsets = new int[]{1, w};

      for (int y = Math.max(2, top); y <= Math.min(h - 3, bottom); y++) {
         for (int x = Math.max(2, left); x <= Math.min(w - 3, right); x++) {
            int i = y * w + x;
            if (solid[i]) {
               for (int stride : offsets) {
                  for (int side = -1; side <= 1; side += 2) {
                     int step = side * stride;
                     if (!solid[i + step]) {
                        edge++;
                        if (glow[i + step] || glow[i + 2 * step]) {
                           litEdge++;
                        }
                     }
                  }

                  int a = i - stride;
                  int b = i + stride;
                  if (solid[a] && solid[b] && difference(tool[i], tool[a]) <= 6 && difference(tool[i], tool[b]) <= 6) {
                     flat++;
                     int g0 = green(lit[a]);
                     int g1 = green(lit[i]);
                     int g2 = green(lit[b]);
                     if (g1 - g0 > 19 && g1 - g2 > 19 || g0 - g1 > 19 && g2 - g1 > 19) {
                        alternating++;
                     }
                  }
               }
            }
         }
      }

      List<Double> offsetsInWidths = new ArrayList<>();
      boolean horizontal = right - left >= bottom - top;
      int start = horizontal ? left : top;
      int end = horizontal ? right : bottom;
      int transverse = horizontal ? h : w;

      for (int along = start + (end - start) / 6; along < end - (end - start) / 6; along++) {
         int near = transverse;
         int far = -1;
         int glowNear = transverse;
         int glowFar = -1;

         for (int across = 0; across < transverse; across++) {
            int i = horizontal ? across * w + along : along * w + across;
            if (solid[i]) {
               near = Math.min(near, across);
               far = across;
            }

            if (glow[i]) {
               glowNear = Math.min(glowNear, across);
               glowFar = across;
            }
         }

         if (far - near >= 3 && glowFar >= 0 && near != 0 && far != transverse - 1) {
            offsetsInWidths.add(Math.abs(glowFar + glowNear - far - near) / (2.0 * (far - near + 1)));
         }
      }

      Collections.sort(offsetsInWidths);
      BufferedImage terrain = modelMask(pose.tool(), pose.terrainClip(), w, h);
      BufferedImage beforeBob = modelMask(pose.tool(), pose.rawClip(), w, h);
      int terrainUnion = 0;
      int terrainIntersection = 0;
      int rawUnion = 0;
      int rawIntersection = 0;
      int nearModel = 0;

      for (int ix = 0; ix < solid.length; ix++) {
         int xx = ix % w;
         int y = ix / w;
         boolean correct = (terrain.getRGB(xx, y) & 0xFF) != 0;
         boolean raw = (beforeBob.getRGB(xx, y) & 0xFF) != 0;
         if (correct || solid[ix]) {
            terrainUnion++;
         }

         if (correct && solid[ix]) {
            terrainIntersection++;
         }

         if (raw || solid[ix]) {
            rawUnion++;
         }

         if (raw && solid[ix]) {
            rawIntersection++;
         }

         if (solid[ix]) {
            boolean fits = false;

            for (int dy = -1; dy <= 1 && !fits; dy++) {
               for (int dx = -1; dx <= 1 && !fits; dx++) {
                  if (xx + dx >= 0 && xx + dx < w && y + dy >= 0 && y + dy < h) {
                     fits = (terrain.getRGB(xx + dx, y + dy) & 0xFF) != 0;
                  }
               }
            }

            if (fits) {
               nearModel++;
            }
         }
      }

      Vector4f a = project(pose.terrainClip(), 0.0F, 0.66F, 0.0F, w, h);
      Vector4f b = project(pose.rawClip(), 0.0F, 0.66F, 0.0F, w, h);
      return new FarmAuraPixels.Measurement(
         mesh,
         vapour,
         edge,
         edge == 0 ? 0.0 : (double)litEdge / edge,
         offsetsInWidths.size(),
         offsetsInWidths.isEmpty() ? 1.0 : offsetsInWidths.get(offsetsInWidths.size() / 2),
         flat,
         flat == 0 ? 1.0 : (double)alternating / flat,
         (double)sx / Math.max(1, mesh),
         (double)sy / Math.max(1, mesh),
         Math.hypot(a.x - b.x, a.y - b.y),
         (double)nearModel / Math.max(1, mesh),
         (double)terrainIntersection / Math.max(1, terrainUnion),
         (double)rawIntersection / Math.max(1, rawUnion)
      );
   }

   private static BufferedImage modelMask(String tool, Matrix4f matrix, int width, int height) throws IOException {
      String directory = "/assets/blockclover/farming/";
      BufferedImage mask = new BufferedImage(width, height, 12);
      Graphics2D graphics = mask.createGraphics();

      try (
         GZIPInputStream stream = new GZIPInputStream(Objects.requireNonNull(FarmAuraPixels.class.getResourceAsStream(directory + "meshes.bin.gz")));
         InputStreamReader reader = new InputStreamReader(
            Objects.requireNonNull(FarmAuraPixels.class.getResourceAsStream(directory + "models.json")), StandardCharsets.UTF_8
         );
      ) {
         ByteBuffer vertices = ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
         JsonArray ranges = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("meshes").getAsJsonArray(tool);
         graphics.setColor(Color.WHITE);

         for (JsonElement element : ranges) {
            JsonArray range = element.getAsJsonArray();
            int first = range.get(1).getAsInt();
            int end = first + range.get(2).getAsInt();

            for (int start = first; start < end; start += 3) {
               Float triangle = new Float();
               boolean forward = true;

               for (int corner = 0; corner < 3; corner++) {
                  int row = (start + corner) * 8 * 4;
                  Vector4f p = project(matrix, vertices.getFloat(row), vertices.getFloat(row + 4), vertices.getFloat(row + 8), width, height);
                  if (p.w <= 0.0F) {
                     forward = false;
                     break;
                  }

                  if (corner == 0) {
                     triangle.moveTo(p.x, p.y);
                  } else {
                     triangle.lineTo(p.x, p.y);
                  }
               }

               if (forward) {
                  triangle.closePath();
                  graphics.fill(triangle);
               }
            }
         }
      } finally {
         graphics.dispose();
      }

      return mask;
   }

   private static Vector4f project(Matrix4f matrix, float x, float y, float z, int w, int h) {
      Vector4f clip = matrix.transform(new Vector4f(x, y, z, 1.0F));
      clip.x = (1.0F + clip.x / clip.w) * w / 2.0F;
      clip.y = (1.0F - clip.y / clip.w) * h / 2.0F;
      return clip;
   }

   private static BufferedImage image(Path dir, String view, String pass) throws IOException {
      Path path = dir.resolve(view + "_" + pass + ".png");
      BufferedImage image = ImageIO.read(path.toFile());
      if (image == null) {
         throw new IOException("Unreadable framebuffer " + path);
      } else {
         return image;
      }
   }

   private static int green(int rgb) {
      return rgb >> 8 & 0xFF;
   }

   private static int difference(int a, int b) {
      return Math.max(Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)), Math.max(Math.abs(green(a) - green(b)), Math.abs((a & 0xFF) - (b & 0xFF))));
   }

   record Measurement(
      int meshPixels,
      int auraPixels,
      int silhouetteSamples,
      double litEdgeFraction,
      int crossSections,
      double medianCenterOffsetInWidths,
      int flatFaceSamples,
      double alternatingFaceFraction,
      double centerX,
      double centerY,
      double viewBobPixels,
      double terrainPrecision,
      double terrainIoU,
      double beforeBobIoU
   ) {
   }

   record Pose(String tool, Matrix4f terrainClip, Matrix4f rawClip) {
   }
}
