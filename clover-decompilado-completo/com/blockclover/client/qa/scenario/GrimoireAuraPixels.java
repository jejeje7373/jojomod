package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.book.CloverBookInk;
import com.blockclover.client.qa.ClientAudit;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

final class GrimoireAuraPixels {
   private GrimoireAuraPixels() {
   }

   static Area silhouette(CloverBookInk.Mesh mesh, Matrix4fc clip, int width, int height) {
      Area cover = new Area();
      float[] vertices = mesh.data();

      for (int v = 0; v < mesh.vertices(); v += 4) {
         Polygon projected = new Polygon();

         for (int i = 0; i < 4; i++) {
            int offset = (v + i) * 6;
            Vector4f p = clip.transform(new Vector4f(vertices[offset], vertices[offset + 1], vertices[offset + 2], 1.0F));
            if (p.w > 0.01F) {
               projected.addPoint(Math.round((1.0F + p.x / p.w) * width * 0.5F), Math.round((1.0F - p.y / p.w) * height * 0.5F));
            }
         }

         if (projected.npoints == 4) {
            cover.add(new Area(projected));
         }
      }

      return cover;
   }

   static void check(ClientAudit.Script audit, String label, GrimoireAuraPixels.Pair pair) throws IOException {
      Area cover = pair.silhouette;
      if (cover != null && !cover.isEmpty()) {
         Path images = audit.output().resolve("screenshots");
         BufferedImage before = ImageIO.read(images.resolve(label + "_before.png").toFile());
         BufferedImage after = ImageIO.read(images.resolve(label + "_after.png").toFile());
         Rectangle box = cover.getBounds();
         box.grow(12, 12);
         box = box.intersection(new Rectangle(0, 0, before.getWidth(), before.getHeight()));
         BufferedImage overlay = new BufferedImage(box.width, box.height, 1);
         Graphics2D pen = overlay.createGraphics();
         pen.translate(-box.x, -box.y);
         pen.drawImage(before, 0, 0, null);
         pen.setColor(new Color(255, 65, 201));
         pen.draw(cover);
         pen.dispose();
         ImageIO.write(overlay, "png", images.resolve(label + "_projection.png").toFile());
         boolean[] paper = new boolean[box.width * box.height];
         boolean[] glow = new boolean[paper.length];
         int totalPaper = 0;
         int predicted = 0;
         int visiblePaper = 0;
         int changed = 0;
         int boundary = 0;
         int lit = 0;

         for (int y = 0; y < box.height; y++) {
            for (int x = 0; x < box.width; x++) {
               int i = y * box.width + x;
               int screenX = x + box.x;
               int screenY = y + box.y;
               int a = before.getRGB(screenX, screenY);
               int b = after.getRGB(screenX, screenY);
               int r = a >> 16 & 0xFF;
               int g = a >> 8 & 0xFF;
               int blue = a & 0xFF;
               paper[i] = r > 100 && r >= g - 3 && g >= blue + 4 && blue >= 65 && r - blue < 100;
               glow[i] = Math.max(Math.abs((b >> 16 & 0xFF) - r), Math.max(Math.abs((b >> 8 & 0xFF) - g), Math.abs((b & 0xFF) - blue))) > 5;
               if (glow[i]) {
                  changed++;
               }

               if (paper[i]) {
                  totalPaper++;
               }

               if (cover.contains(screenX + 0.5, screenY + 0.5)) {
                  predicted++;
                  if (paper[i]) {
                     visiblePaper++;
                  }
               }
            }
         }

         for (int y = 4; y < box.height - 4; y++) {
            for (int x = 4; x < box.width - 4; x++) {
               int ix = y * box.width + x;
               if (paper[ix] && (!paper[ix - 1] || !paper[ix + 1] || !paper[ix - box.width] || !paper[ix + box.width])) {
                  int sx = x + box.x;
                  int sy = y + box.y;
                  if (cover.intersects(sx - 4, sy - 4, 9.0, 9.0) && !cover.contains(sx - 4, sy - 4, 9.0, 9.0)) {
                     boundary++;
                     boolean lightsEdge = false;

                     for (int dy = -3; dy <= 3 && !lightsEdge; dy++) {
                        for (int dx = -3; dx <= 3 && !lightsEdge; dx++) {
                           lightsEdge = glow[ix + dy * box.width + dx];
                        }
                     }

                     if (lightsEdge) {
                        lit++;
                     }
                  }
               }
            }
         }

         double paperOnBoard = (double)visiblePaper / Math.max(1, totalPaper);
         double coverage = (double)lit / Math.max(1, boundary);
         String detail = String.format(
            Locale.ROOT,
            "%d physical parchment pixels, %.1f%% inside the complete projected book (%d projected pixels), %d changed pixels, %d/%d physical edge pixels illuminated",
            totalPaper,
            100.0 * paperOnBoard,
            predicted,
            changed,
            lit,
            boundary
         );
         HageQa.result(
            audit,
            label + "_framebuffer_registration",
            totalPaper >= 200 && visiblePaper > 0.2 * predicted && paperOnBoard > 0.89 && boundary >= 20 && coverage > 0.7 && changed >= 150,
            detail
         );
      } else {
         audit.fail(label + " missing physical book geometry");
      }
   }

   static final class Pair {
      Area silhouette;
      boolean drew;
      int written;
   }
}
