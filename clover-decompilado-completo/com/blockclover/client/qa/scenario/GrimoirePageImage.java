package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.book.CloverBookInk;
import com.blockclover.client.qa.ClientAudit;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

final class GrimoirePageImage {
   private static final Map<Identifier, GrimoirePageImage.Layout> LAYOUTS = new HashMap<>();
   private final int width;
   private final int height;
   private final float aura;
   private final List<GrimoirePageImage.Face> faces = new ArrayList<>();
   private static final int ROW_SHIFT = 15;
   private static final int FACE_SHIFT = 30;

   GrimoirePageImage(CloverBookInk.Mesh mesh, Matrix4f clip, int width, int height, float aura) {
      this.width = width;
      this.height = height;
      this.aura = aura;
      GrimoirePageImage.Layout layout = LAYOUTS.computeIfAbsent(mesh.map(), GrimoirePageImage.Layout::read);

      for (int i = 0; i < mesh.vertices(); i += 4) {
         this.faces.add(new GrimoirePageImage.Face(mesh.data(), i * 6, clip, layout));
      }
   }

   static boolean openSpread(CloverBookInk.Mesh mesh, Vector3f out) {
      float[] data = mesh.data();
      int count = 0;
      Vector3f back = null;
      Vector3f front = null;
      GrimoirePageImage.Layout layout = LAYOUTS.computeIfAbsent(mesh.map(), GrimoirePageImage.Layout::read);
      out.zero();

      for (int i = 0; i < mesh.vertices(); i += 4) {
         int base = i * 6;
         int kind = layout.kind(data, base);
         if (kind > 0) {
            for (int j = base; j < base + 24; j += 6) {
               out.add(data[j], data[j + 1], data[j + 2]);
            }

            count += 4;
            boolean outer = layout.width * Math.abs(data[base + 3] - data[base + 15]) > 2.0F;
            boolean backDeck = outer && kind == 1;
            boolean frontDeck = outer && kind == 2;
            if (backDeck || frontDeck) {
               Vector3f normal = faceNormal(data, base);
               Vector3f centre = new Vector3f(
                  (data[base] + data[base + 12]) * 0.5F, (data[base + 1] + data[base + 13]) * 0.5F, (data[base + 2] + data[base + 14]) * 0.5F
               );
               if (-normal.dot(centre) > 0.1F * centre.length()) {
                  if (backDeck) {
                     back = normal;
                  } else {
                     front = normal;
                  }
               }
            }
         }
      }

      if (count > 0) {
         out.div(count);
      }

      return back != null && front != null && back.dot(front) > 0.1F;
   }

   private static Vector3f faceNormal(float[] d, int base) {
      Vector3f across = new Vector3f(d[base + 6] - d[base], d[base + 7] - d[base + 1], d[base + 8] - d[base + 2]);
      Vector3f down = new Vector3f(d[base + 18] - d[base], d[base + 19] - d[base + 1], d[base + 20] - d[base + 2]);
      Vector3f normal = across.cross(down);
      return normal.lengthSquared() > 0.0F ? normal.normalize() : normal;
   }

   static GrimoirePageImage.LeafGauge leafGauge(CloverBookInk.Mesh mesh) {
      float[] d = mesh.data();
      ArrayList<Vector3f> centers = new ArrayList<>();
      GrimoirePageImage.Layout layout = LAYOUTS.computeIfAbsent(mesh.map(), GrimoirePageImage.Layout::read);

      for (int i = 0; i < mesh.vertices(); i += 4) {
         int k = i * 6;
         if (layout.kind(d, k) == 3 && !(layout.width * Math.abs(d[k + 3] - d[k + 15]) < 2.0F)) {
            centers.add(new Vector3f(d[k] + d[k + 12], d[k + 1] + d[k + 13], d[k + 2] + d[k + 14]).mul(0.5F));
         }
      }

      double least = Double.POSITIVE_INFINITY;

      for (int ix = 0; ix < centers.size(); ix += 2) {
         if (ix + 1 == centers.size()) {
            return new GrimoirePageImage.LeafGauge(-1, 0.0);
         }

         least = Math.min(least, (double)centers.get(ix).distance((Vector3fc)centers.get(ix + 1)));
      }

      return new GrimoirePageImage.LeafGauge(centers.size() / 2, least);
   }

   private int coincidentPages() {
      int count = 0;

      for (int i = 0; i < this.faces.size(); i++) {
         GrimoirePageImage.Face a = this.faces.get(i);
         if (a.page) {
            for (int j = i + 1; j < this.faces.size(); j++) {
               GrimoirePageImage.Face b = this.faces.get(j);
               if (b.page && a.normal.dot(b.normal) > 0.99999 && a.center.distanceSquared(b.center) < 1.0E-10) {
                  count++;
               }
            }
         }
      }

      return count;
   }

   private GrimoirePageImage.Edge[] hingeEdges() {
      GrimoirePageImage.Edge[][] choices = new GrimoirePageImage.Edge[2][2];

      for (GrimoirePageImage.Face face : this.faces) {
         if (face.kind < 0) {
            int side = -face.kind - 1;
            boolean firstIsLong = face.world[0].distanceSquared(face.world[1]) > face.world[0].distanceSquared(face.world[3]);
            choices[side][0] = edge(face, 0, firstIsLong ? 1 : 3);
            choices[side][1] = edge(face, 2, firstIsLong ? 3 : 1);
         }
      }

      GrimoirePageImage.Edge[] pair = new GrimoirePageImage.Edge[2];
      float best = Float.POSITIVE_INFINITY;

      for (GrimoirePageImage.Edge a : choices[0]) {
         for (GrimoirePageImage.Edge b : choices[1]) {
            if (a != null && b != null) {
               float d = a.center.distanceSquared(b.center);
               if (d < best) {
                  best = d;
                  pair[0] = a;
                  pair[1] = b;
               }
            }
         }
      }

      if (pair[0] == null) {
         throw new IllegalStateException("Missing outer book board at binding probe");
      } else {
         return pair;
      }
   }

   private static GrimoirePageImage.Edge edge(GrimoirePageImage.Face face, int a, int b) {
      Vector3f center = new Vector3f(face.world[a]).lerp(face.world[b], 0.5F);
      boolean aIsHead = face.world[a].y > face.world[b].y;
      return new GrimoirePageImage.Edge(center, face.clip[aIsHead ? a : b], face.clip[aIsHead ? b : a]);
   }

   private GrimoirePageImage.Pixel bindingPixel(GrimoirePageImage.Edge[] edges, float across, float down) {
      Vector4f a = new Vector4f(edges[0].head).lerp(edges[0].foot, down);
      Vector4f b = new Vector4f(edges[1].head).lerp(edges[1].foot, down);
      return this.project(a.lerp(b, across));
   }

   private static boolean backing(int rgb, boolean magenta) {
      int r = rgb >> 16 & 0xFF;
      int g = rgb >> 8 & 0xFF;
      int b = rgb & 0xFF;
      return magenta ? r > 30 && r > 1.45 * g && b > 1.35 * g : g > 30 && g > 1.6 * r && b > 1.6 * r;
   }

   private static int backingArea(BufferedImage image, boolean magenta) {
      int seen = 0;

      for (int y = 8; y < image.getHeight(); y += 16) {
         for (int x = 8; x < image.getWidth(); x += 16) {
            if (backing(image.getRGB(x, y), magenta)) {
               seen++;
            }
         }
      }

      return seen;
   }

   static void checkBinding(ClientAudit.Script audit, String name, GrimoirePageImage a, BufferedImage left, GrimoirePageImage b, BufferedImage right) {
      int m = backingArea(left, true);
      int c = backingArea(right, false);
      HageQa.result(
         audit,
         name + "_backing_visible",
         m > a.width * a.height / 5120 && c > b.width * b.height / 5120,
         m + " magenta and " + c + " cyan background swatches outside the book"
      );
      GrimoirePageImage.Edge[] first = a.hingeEdges();
      GrimoirePageImage.Edge[] second = b.hingeEdges();
      boolean[] seen = new boolean[a.width * a.height];
      int[] samples = new int[3];
      int[] leaking = new int[3];
      int x0 = a.width;
      int y0 = a.height;
      int x1 = -1;
      int y1 = -1;

      for (int y = 1; y < 500; y++) {
         float down = y / 500.0F;
         int part = down < 0.08F ? 0 : (down > 0.92F ? 2 : 1);

         for (int x = 1; x < 80; x++) {
            float across = x / 80.0F;
            GrimoirePageImage.Pixel p = a.bindingPixel(first, across, down);
            GrimoirePageImage.Pixel q = b.bindingPixel(second, across, down);
            int px = (int)p.x;
            int py = (int)p.y;
            int qx = (int)q.x;
            int qy = (int)q.y;
            if (px >= 0 && py >= 0 && px < a.width && py < a.height && qx >= 0 && qy >= 0 && qx < b.width && qy < b.height) {
               int pixel = py * a.width + px;
               if (!seen[pixel]) {
                  seen[pixel] = true;
                  samples[part]++;
                  if (backing(left.getRGB(px, py), true) && backing(right.getRGB(qx, qy), false)) {
                     leaking[part]++;
                     x0 = Math.min(x0, px);
                     y0 = Math.min(y0, py);
                     x1 = Math.max(x1, px);
                     y1 = Math.max(y1, py);
                  }
               }
            }
         }
      }

      String[] parts = new String[]{"head", "gutter", "foot"};

      for (int i = 0; i < parts.length; i++) {
         HageQa.result(
            audit,
            name + "_bound_" + parts[i],
            samples[i] >= 20 && leaking[i] <= 2,
            leaking[i]
               + " of "
               + samples[i]
               + " distinct binding pixels changed with the backing"
               + (leaking[i] == 0 ? "" : " (left capture bounds " + x0 + "," + y0 + " to " + x1 + "," + y1 + ")")
         );
      }
   }

   private double projectedPrint(GrimoirePageImage.Face face, BufferedImage atlas, float pixelX, float pixelY) {
      float x = 2.0F * pixelX / this.width - 1.0F;
      float y = 1.0F - 2.0F * pixelY / this.height;
      Vector4f origin = face.clip[0];
      Vector4f across = face.clip[1];
      Vector4f down = face.clip[3];
      float ax = across.x - origin.x - x * (across.w - origin.w);
      float bx = down.x - origin.x - x * (down.w - origin.w);
      float ay = across.y - origin.y - y * (across.w - origin.w);
      float by = down.y - origin.y - y * (down.w - origin.w);
      float rx = x * origin.w - origin.x;
      float ry = y * origin.w - origin.y;
      float det = ax * by - ay * bx;
      if (Math.abs(det) < 1.0E-10F) {
         return Double.NaN;
      } else {
         float s = (rx * by - ry * bx) / det;
         float t = (ax * ry - ay * rx) / det;
         float u = face.u[0] + s * (face.u[1] - face.u[0]) + t * (face.u[3] - face.u[0]);
         float v = face.v[0] + s * (face.v[1] - face.v[0]) + t * (face.v[3] - face.v[0]);
         int tx = Math.clamp((long)((int)(u * atlas.getWidth())), 0, atlas.getWidth() - 1);
         int ty = Math.clamp((long)((int)(v * atlas.getHeight())), 0, atlas.getHeight() - 1);
         return luma(atlas.getRGB(tx, ty));
      }
   }

   private GrimoirePageImage.Pixel project(Vector4f p) {
      float k = 1.0F / p.w;
      return new GrimoirePageImage.Pixel((1.0F + p.x * k) * this.width / 2.0F, (1.0F - p.y * k) * this.height / 2.0F, k);
   }

   private int[] visibleFaces() {
      int[] owner = new int[this.width * this.height];
      Arrays.fill(owner, -1);
      float[] nearest = new float[owner.length];

      for (int i = 0; i < this.faces.size(); i++) {
         Vector4f[] corners = this.faces.get(i).clip;
         GrimoirePageImage.Pixel a = this.project(corners[0]);
         GrimoirePageImage.Pixel b = this.project(corners[1]);
         GrimoirePageImage.Pixel c = this.project(corners[2]);
         GrimoirePageImage.Pixel d = this.project(corners[3]);
         this.triangle(i, a, b, c, owner, nearest);
         this.triangle(i, a, c, d, owner, nearest);
      }

      return owner;
   }

   private void triangle(int face, GrimoirePageImage.Pixel a, GrimoirePageImage.Pixel b, GrimoirePageImage.Pixel c, int[] owner, float[] nearest) {
      float area = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
      if (!(area >= -0.001F) && !(a.inverseW <= 0.0F) && !(b.inverseW <= 0.0F) && !(c.inverseW <= 0.0F)) {
         int x0 = Math.max(0, (int)Math.floor(Math.min(a.x, Math.min(b.x, c.x))));
         int y0 = Math.max(0, (int)Math.floor(Math.min(a.y, Math.min(b.y, c.y))));
         int x1 = Math.min(this.width - 1, (int)Math.ceil(Math.max(a.x, Math.max(b.x, c.x))));
         int y1 = Math.min(this.height - 1, (int)Math.ceil(Math.max(a.y, Math.max(b.y, c.y))));

         for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
               float dx = x + 0.5F - a.x;
               float dy = y + 0.5F - a.y;
               float u = (dx * (c.y - a.y) - dy * (c.x - a.x)) / area;
               float v = ((b.x - a.x) * dy - (b.y - a.y) * dx) / area;
               if (!(u < 0.0F) && !(v < 0.0F) && !(u + v > 1.0F)) {
                  float depth = (1.0F - u - v) * a.inverseW + u * b.inverseW + v * c.inverseW;
                  int index = y * this.width + x;
                  if (depth > nearest[index]) {
                     nearest[index] = depth;
                     owner[index] = face;
                  }
               }
            }
         }
      }
   }

   private Map<Long, GrimoirePageImage.Texel> texels(BufferedImage image, BufferedImage atlas) {
      if (image.getWidth() == this.width && image.getHeight() == this.height) {
         Map<Long, GrimoirePageImage.Texel> out = new HashMap<>();
         int[] owner = this.visibleFaces();

         for (int f = 0; f < this.faces.size(); f++) {
            GrimoirePageImage.Face face = this.faces.get(f);
            if (face.page) {
               float us = face.u[1] - face.u[0];
               float vs = face.v[1] - face.v[0];
               float ut = face.u[3] - face.u[0];
               float vt = face.v[3] - face.v[0];
               float det = us * vt - vs * ut;
               if (det != 0.0F) {
                  int x0 = (int)Math.ceil(Math.min(face.u[0], face.u[2]) * atlas.getWidth());
                  int x1 = (int)Math.floor(Math.max(face.u[0], face.u[2]) * atlas.getWidth());
                  int y0 = (int)Math.ceil(Math.min(face.v[0], face.v[2]) * atlas.getHeight());
                  int y1 = (int)Math.floor(Math.max(face.v[0], face.v[2]) * atlas.getHeight());

                  for (int ty = y0; ty < y1; ty++) {
                     for (int tx = x0; tx < x1; tx++) {
                        float du = (tx + 0.5F) / atlas.getWidth() - face.u[0];
                        float dv = (ty + 0.5F) / atlas.getHeight() - face.v[0];
                        float s = (du * vt - dv * ut) / det;
                        float t = (dv * us - du * vs) / det;
                        GrimoirePageImage.Pixel p = this.project(face.point(s, t));
                        int x = (int)Math.floor(p.x);
                        int y = (int)Math.floor(p.y);
                        if (x >= 1 && y >= 1 && x < this.width - 1 && y < this.height - 1) {
                           int index = y * this.width + x;
                           if (owner[index] == f
                              && owner[index - 1] == f
                              && owner[index + 1] == f
                              && owner[index - this.width] == f
                              && owner[index + this.width] == f) {
                              double print = luma(atlas.getRGB(tx, ty));
                              double lo = print;
                              double hi = print;

                              for (int corner = 0; corner < 4; corner++) {
                                 double sample = this.projectedPrint(
                                    face, atlas, x + ((corner & 1) == 0 ? 0.15F : 0.85F), y + ((corner & 2) == 0 ? 0.15F : 0.85F)
                                 );
                                 lo = Math.min(lo, sample);
                                 hi = Math.max(hi, sample);
                              }

                              long key = (long)f << 30 | (long)ty << 15 | tx;
                              out.put(key, new GrimoirePageImage.Texel(luma(image.getRGB(x, y)), lo, hi, p.x, p.y));
                           }
                        }
                     }
                  }
               }
            }
         }

         return out;
      } else {
         throw new IllegalArgumentException("Framebuffer size changed");
      }
   }

   private static double luma(int rgb) {
      return 0.2126 * (rgb >> 16 & 0xFF) + 0.7152 * (rgb >> 8 & 0xFF) + 0.0722 * (rgb & 0xFF);
   }

   static void compare(
      ClientAudit.Script s,
      String name,
      BufferedImage atlas,
      GrimoirePageImage a,
      BufferedImage left,
      GrimoirePageImage b,
      BufferedImage right,
      boolean casting
   ) {
      Map<Long, GrimoirePageImage.Texel> before = a.texels(left, atlas);
      Map<Long, GrimoirePageImage.Texel> after = b.texels(right, atlas);
      int row = 32768;
      int[] paperNeighbours = new int[]{2, -2, 2 * row, -2 * row, 1, -1, row, -row, 4, -4, 4 * row, -4 * row, 8, -8, 8 * row, -8 * row};
      int[] tested = new int[a.faces.size()];
      int[] correct = new int[tested.length];
      int[] reversals = new int[tested.length];
      double travel = 0.0;
      int total = 0;

      for (Entry<Long, GrimoirePageImage.Texel> entry : before.entrySet()) {
         long key = entry.getKey();
         GrimoirePageImage.Texel ink = entry.getValue();
         GrimoirePageImage.Texel otherInk = after.get(key);
         if (otherInk != null && !(Math.max(ink.maxPrint, otherInk.maxPrint) >= 120.0)) {
            for (int offset : paperNeighbours) {
               GrimoirePageImage.Texel paper = before.get(key + offset);
               GrimoirePageImage.Texel otherPaper = after.get(key + offset);
               if (paper != null
                  && otherPaper != null
                  && !(paper.minPrint <= Math.max(130.0, ink.maxPrint + 75.0))
                  && !(otherPaper.minPrint <= Math.max(130.0, otherInk.maxPrint + 75.0))
                  && !(Math.hypot(paper.x - ink.x, paper.y - ink.y) < 2.0)
                  && !(Math.hypot(otherPaper.x - otherInk.x, otherPaper.y - otherInk.y) < 2.0)) {
                  double c0 = (paper.luminance - ink.luminance) / Math.max(32.0, paper.luminance);
                  double c1 = (otherPaper.luminance - otherInk.luminance) / Math.max(32.0, otherPaper.luminance);
                  int face = (int)(key >> 30);
                  tested[face]++;
                  if (Math.min(c0, c1) > 0.045) {
                     correct[face]++;
                  }

                  if (Math.max(c0, c1) > 0.1 && Math.min(c0, c1) < -0.025) {
                     reversals[face]++;
                  }

                  travel += Math.hypot(ink.x - otherInk.x, ink.y - otherInk.y);
                  total++;
                  break;
               }
            }
         }
      }

      int overlaps = Math.max(a.coincidentPages(), b.coincidentPages());
      HageQa.result(s, name + "_separated", overlaps == 0, overlaps + " coincident same-facing page pairs");
      HageQa.result(
         s,
         name + "_observed",
         total >= 100 && travel / total > a.width * 0.01 && (casting ? a.aura > 0.0F && b.aura > 0.0F : a.aura == 0.0F && b.aura == 0.0F),
         String.format(
            Locale.ROOT, "%d matched ink/paper pairs, mean camera displacement %.1f px, aura %.2f/%.2f", total, travel / Math.max(1, total), a.aura, b.aura
         )
      );
      int scored = 0;

      for (int f = 0; f < tested.length; f++) {
         if (tested[f] >= 45) {
            scored++;
            HageQa.result(
               s,
               name + "_face_" + f,
               correct[f] >= 0.65 * tested[f] && reversals[f] <= 0.12 * tested[f],
               String.format(
                  Locale.ROOT,
                  "%d corresponding glyphs, %.1f%% legible in both views, %.1f%% reversed contrast",
                  tested[f],
                  100.0 * correct[f] / tested[f],
                  100.0 * reversals[f] / tested[f]
               )
            );
         }
      }

      if (scored == 0) {
         s.fail(name + " no unobscured written face supplied 45 glyphs");
      }
   }

   private record Edge(Vector3f center, Vector4f head, Vector4f foot) {
   }

   private static final class Face {
      final Vector4f[] clip = new Vector4f[4];
      final Vector3f[] world = new Vector3f[4];
      final float[] u = new float[4];
      final float[] v = new float[4];
      final Vector3f center = new Vector3f();
      final Vector3f normal;
      final boolean page;
      final int kind;

      Face(float[] d, int base, Matrix4f camera, GrimoirePageImage.Layout layout) {
         this.kind = layout.kind(d, base);
         this.page = this.kind > 0;

         for (int i = 0; i < 4; i++) {
            int k = base + i * 6;
            this.center.add(d[k], d[k + 1], d[k + 2]);
            this.world[i] = new Vector3f(d[k], d[k + 1], d[k + 2]);
            this.clip[i] = camera.transform(new Vector4f(d[k], d[k + 1], d[k + 2], 1.0F));
            this.u[i] = d[k + 3];
            this.v[i] = d[k + 4];
         }

         this.center.mul(0.25F);
         this.normal = GrimoirePageImage.faceNormal(d, base);
      }

      Vector4f point(float s, float t) {
         return new Vector4f(this.clip[0]).mul(1.0F - s - t).fma(s, this.clip[1]).fma(t, this.clip[3]);
      }
   }

   private record Island(float left, float top, float right, float bottom, int kind) {
      boolean contains(float u0, float v0, float u1, float v1) {
         return u0 >= this.left - 0.001F && u1 <= this.right + 0.001F && u1 > u0 && Math.abs(v0 - this.top) < 0.001F && Math.abs(v1 - this.bottom) < 0.001F;
      }
   }

   private record Layout(float width, float height, List<GrimoirePageImage.Island> islands) {
      static GrimoirePageImage.Layout read(Identifier map) {
         String file = map.getPath().substring(map.getPath().lastIndexOf(47) + 1).replace("_glow.png", ".geo.json");
         Identifier resource = map.withPath("geckolib/models/grimoire/" + file);

         try {
            GrimoirePageImage.Layout var28;
            try (BufferedReader input = Minecraft.getInstance().getResourceManager().openAsReader(resource)) {
               JsonObject geo = JsonParser.parseReader(input).getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
               JsonObject bounds = geo.getAsJsonObject("description");
               ArrayList<GrimoirePageImage.Island> islands = new ArrayList<>();

               for (JsonElement value : geo.getAsJsonArray("bones")) {
                  JsonObject bone = value.getAsJsonObject();
                  String name = bone.get("name").getAsString();
                  int kind = name.equals("pages") ? 1 : (name.equals("pages_front") ? 2 : (name.startsWith("page_flip_") ? 3 : 0));
                  if (name.equals("cover_back")) {
                     kind = -1;
                  }

                  if (name.equals("cover_front")) {
                     kind = -2;
                  }

                  if (kind != 0) {
                     for (JsonElement cube : bone.getAsJsonArray("cubes")) {
                        JsonObject faces = cube.getAsJsonObject().getAsJsonObject("uv");

                        for (String side : new String[]{"north", "south"}) {
                           if ((kind != -1 || side.equals("south")) && (kind != -2 || side.equals("north")) && faces.has(side)) {
                              JsonObject face = faces.getAsJsonObject(side);
                              JsonArray uv = face.getAsJsonArray("uv");
                              JsonArray size = face.getAsJsonArray("uv_size");
                              float x = uv.get(0).getAsFloat();
                              float y = uv.get(1).getAsFloat();
                              GrimoirePageImage.Island island = new GrimoirePageImage.Island(
                                 x, y, x + size.get(0).getAsFloat(), y + size.get(1).getAsFloat(), kind
                              );
                              if (!islands.contains(island)) {
                                 islands.add(island);
                              }
                           }
                        }
                     }
                  }
               }

               var28 = new GrimoirePageImage.Layout(bounds.get("texture_width").getAsFloat(), bounds.get("texture_height").getAsFloat(), islands);
            }

            return var28;
         } catch (IOException var27) {
            throw new UncheckedIOException(var27);
         }
      }

      int kind(float[] d, int k) {
         float u0 = this.width * Math.min(d[k + 3], d[k + 15]);
         float u1 = this.width * Math.max(d[k + 3], d[k + 15]);
         float v0 = this.height * Math.min(d[k + 4], d[k + 16]);
         float v1 = this.height * Math.max(d[k + 4], d[k + 16]);

         for (GrimoirePageImage.Island island : this.islands) {
            if (island.contains(u0, v0, u1, v1)) {
               return island.kind;
            }
         }

         return 0;
      }
   }

   record LeafGauge(int sheets, double minThickness) {
   }

   private record Pixel(float x, float y, float inverseW) {
   }

   private record Texel(double luminance, double minPrint, double maxPrint, float x, float y) {
   }
}
