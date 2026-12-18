package com.blockclover.client.encounter;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

final class ManaSealMesh implements AutoCloseable {
   static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Data0", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Data1", GpuFormat.RGBA32_FLOAT)
      .build();
   static final int SEAL = 0;
   static final int MIST = 1;
   static final int CREST = 2;
   static final int MOTES = 3;
   static final int FRAME = 0;
   static final int ARCH = 1;
   static final int WINGS = 2;
   static final int TUBE = 3;
   private static final int STRIDE = 11;
   private static final int[] QUAD = new int[]{0, 1, 2, 0, 2, 3};
   private static final float[] NONE = new float[4];
   private final FloatArrayList vertices = new FloatArrayList();
   private final int[] ends = new int[4];
   private GpuBuffer gpu;

   private ManaSealMesh() {
   }

   GpuBuffer gpu() {
      return this.gpu;
   }

   int first(int part) {
      return part == 0 ? 0 : this.ends[part - 1];
   }

   int count(int part) {
      return this.ends[part] - this.first(part);
   }

   static ManaSealMesh fixed(ManaSealStyle.Gate g, ManaSealStyle.MistModel model) {
      ManaSealMesh mesh = new ManaSealMesh();
      float[] r = g.seal().rect();
      float[] size = g.seal().size();
      mesh.quad(
         new Vector3f(r[0], r[1], 0.0F),
         new Vector3f(r[2], r[1], 0.0F),
         new Vector3f(r[2], r[3], 0.0F),
         new Vector3f(r[0], r[3], 0.0F),
         new float[]{0.0F, size[1], size[0], size[1], size[0], 0.0F, 0.0F, 0.0F},
         NONE
      );
      mesh.ends[0] = mesh.size();

      for (float[] lump : model.lumps()) {
         mesh.puff(model.variants()[(int)lump[0]], lump[1], lump[2], new float[]{lump[3], lump[4], (float)Math.toRadians(lump[5]), 0.0F});
      }

      for (int k = 0; k < g.mist().wisps().count(); k++) {
         mesh.puff(model.variants()[k % model.variants().length], 0.0F, 0.0F, new float[]{k, 0.0F, 0.0F, 1.0F});
      }

      mesh.ends[1] = mesh.size();
      mesh.crest(g.glow().crest());
      mesh.ends[2] = mesh.size();
      float[] shade = g.motes().faceShade();

      for (int i = 0; i < g.motes().count(); i++) {
         for (int face = 0; face < 6; face++) {
            int axis = face / 2;
            float h = 0.03125F;
            Vector3f n = new Vector3f().setComponent(axis, face % 2 == 0 ? h : -h);
            Vector3f u = new Vector3f().setComponent((axis + 1) % 3, h);
            Vector3f v = new Vector3f().setComponent((axis + 2) % 3, h);
            mesh.quad(
               new Vector3f(n).sub(u).sub(v),
               new Vector3f(n).add(u).sub(v),
               new Vector3f(n).add(u).add(v),
               new Vector3f(n).sub(u).add(v),
               null,
               new float[]{i, shade[face], 0.0F, 0.0F}
            );
         }
      }

      mesh.ends[3] = mesh.size();
      return mesh;
   }

   static ManaSealMesh fitted(ManaSealStyle.Gate g, float width, float leftWing, float rightWing) {
      ManaSealMesh mesh = new ManaSealMesh();
      float sx = width / 7.0F;
      mesh.frame(g, sx);
      mesh.ends[0] = mesh.size();
      float[][] outline = g.veil().outline();

      for (int i = 1; i < outline.length - 1; i++) {
         for (int at : new int[]{0, i, i + 1}) {
            mesh.vertex(new Vector3f(outline[at][0] * sx, outline[at][1], 0.0F), NONE, NONE);
         }
      }

      mesh.ends[1] = mesh.size();
      float[] heights = g.veil().wing().heights();

      for (int s = -1; s <= 1; s += 2) {
         float wing = s < 0 ? leftWing : rightWing;
         float x0 = s * width / 2.0F;
         float x1 = s * (width / 2.0F + wing);
         if (wing > 0.0F) {
            mesh.quad(
               new Vector3f(x0, 0.0F, 0.0F),
               new Vector3f(x1, 0.0F, 0.0F),
               new Vector3f(x1, heights[1], 0.0F),
               new Vector3f(x0, heights[0], 0.0F),
               new float[]{0.0F, 0.0F, wing, 0.0F, wing, 0.0F, 0.0F, 0.0F},
               NONE
            );
         }
      }

      mesh.ends[2] = mesh.size();
      mesh.tube(outline, sx, g.glow().sides(), g.glow().arch().radius());
      mesh.ends[3] = mesh.size();
      return mesh;
   }

   private void frame(ManaSealStyle.Gate g, float sx) {
      Vector3f light = new Vector3f(g.light()).normalize();
      float mid = g.frame().rowPx() / 2.0F;
      float[][] segments = g.segments();

      for (int i = 0; i < segments.length; i++) {
         float[] s = segments[i];
         float k = s[9] != 0.0F ? sx : 1.0F;
         float px = s[6];
         float t = px / 32.0F;
         Vector3f a = new Vector3f(s[0] * k, s[1], s[2]);
         Vector3f b = new Vector3f(s[3] * k, s[4], s[5]);
         Vector3f dir = new Vector3f(b).sub(a).normalize();
         Vector3f u = new Vector3f(dir).cross(0.0F, 0.0F, 1.0F);
         if (u.lengthSquared() < 1.0E-6F) {
            u.set(1.0F, 0.0F, 0.0F);
         } else {
            u.normalize();
         }

         Vector3f v = new Vector3f(dir).cross(u);
         a.fma(-t, dir);
         b.fma(t, dir);
         float u0 = i * 7 % (int)g.frame().size()[0];
         float u1 = u0 + a.distance(b) * 16.0F;
         float r0 = mid - px / 2.0F;
         float r1 = mid + px / 2.0F;
         float[] along = new float[]{u0, r0, u0, r1, u1, r1, u1, r0};
         float[] cap = new float[]{u0, r0, u0 + px, r0, u0 + px, r1, u0, r1};
         float[] box = new float[]{s[7], (s[1] + s[4]) / 2.0F, s[8]};

         for (int sign = 1; sign >= -1; sign -= 2) {
            this.face(
               light,
               new Vector3f(u).mul(sign),
               along,
               box,
               corner(a, u, v, t, sign, -1),
               corner(a, u, v, t, sign, 1),
               corner(b, u, v, t, sign, 1),
               corner(b, u, v, t, sign, -1)
            );
            this.face(
               light,
               new Vector3f(v).mul(sign),
               along,
               box,
               corner(a, u, v, t, -1, sign),
               corner(a, u, v, t, 1, sign),
               corner(b, u, v, t, 1, sign),
               corner(b, u, v, t, -1, sign)
            );
            Vector3f end = sign > 0 ? b : a;
            this.face(
               light,
               new Vector3f(dir).mul(sign),
               cap,
               box,
               corner(end, u, v, t, -1, -1),
               corner(end, u, v, t, 1, -1),
               corner(end, u, v, t, 1, 1),
               corner(end, u, v, t, -1, 1)
            );
         }
      }
   }

   private static Vector3f corner(Vector3f end, Vector3f u, Vector3f v, float t, int su, int sv) {
      return new Vector3f(end).fma(su * t, u).fma(sv * t, v);
   }

   private void face(Vector3f light, Vector3f normal, float[] uv, float[] box, Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3) {
      float lit = normal.dot(light) > 0.25F ? 1.0F : 0.0F;
      Vector3f[] p = new Vector3f[]{p0, p1, p2, p3};

      for (int j : QUAD) {
         this.vertex(p[j], new float[]{uv[j * 2], uv[j * 2 + 1], box[0] + lit, box[1]}, new float[]{box[2], 0.0F, 0.0F, 0.0F});
      }
   }

   private void puff(float[][] quads, float x, float y, float[] data) {
      for (float[] q : quads) {
         for (int c : QUAD) {
            this.vertex(new Vector3f(q[c * 5], q[c * 5 + 1], q[c * 5 + 2]), new float[]{q[c * 5 + 3], q[c * 5 + 4], x, y}, data);
         }
      }
   }

   private void crest(ManaSealStyle.Orb orb) {
      int around = 24;
      int down = 14;
      Vector3f center = new Vector3f(orb.center());

      for (int j = 0; j < down; j++) {
         for (int i = 0; i < around; i++) {
            Vector3f[] n = new Vector3f[]{
               ball(i, j, around, down), ball(i + 1, j, around, down), ball(i + 1, j + 1, around, down), ball(i, j + 1, around, down)
            };

            for (int c : QUAD) {
               this.vertex(new Vector3f(n[c]).mul(orb.radius()).add(center), new float[]{n[c].x, n[c].y, n[c].z, 0.0F}, NONE);
            }
         }
      }
   }

   private static Vector3f ball(int i, int j, int around, int down) {
      double a = i * 2 * Math.PI / around;
      double b = j * Math.PI / down;
      return new Vector3f((float)(Math.sin(b) * Math.cos(a)), (float)Math.cos(b), (float)(Math.sin(b) * Math.sin(a)));
   }

   private void tube(float[][] outline, float sx, int sides, float radius) {
      Vector3f[][] ring = new Vector3f[outline.length][sides];
      Vector3f[][] normal = new Vector3f[outline.length][sides];

      for (int i = 0; i < outline.length; i++) {
         float[] next = outline[Math.min(i + 1, outline.length - 1)];
         float[] prior = outline[Math.max(i - 1, 0)];
         Vector3f tangent = new Vector3f((next[0] - prior[0]) * sx, next[1] - prior[1], 0.0F).normalize();
         Vector3f across = new Vector3f(tangent).cross(0.0F, 0.0F, 1.0F);

         for (int j = 0; j < sides; j++) {
            double a = j * 2 * Math.PI / sides;
            normal[i][j] = new Vector3f(across).mul((float)Math.cos(a)).add(0.0F, 0.0F, (float)Math.sin(a));
            ring[i][j] = new Vector3f(outline[i][0] * sx, outline[i][1], 0.0F).fma(radius, normal[i][j]);
         }
      }

      for (int i = 1; i < outline.length; i++) {
         for (int j = 0; j < sides; j++) {
            int[][] at = new int[][]{{i - 1, j}, {i - 1, (j + 1) % sides}, {i, (j + 1) % sides}, {i, j}};

            for (int c : QUAD) {
               Vector3f n = normal[at[c][0]][at[c][1]];
               this.vertex(ring[at[c][0]][at[c][1]], new float[]{n.x, n.y, n.z, 0.0F}, NONE);
            }
         }
      }
   }

   private void quad(Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, float[] uv, float[] data) {
      Vector3f[] p = new Vector3f[]{p0, p1, p2, p3};

      for (int j : QUAD) {
         this.vertex(p[j], uv == null ? data : new float[]{uv[j * 2], uv[j * 2 + 1], 0.0F, 0.0F}, uv == null ? NONE : data);
      }
   }

   private void vertex(Vector3f p, float[] a, float[] b) {
      this.vertices.add(p.x);
      this.vertices.add(p.y);
      this.vertices.add(p.z);

      for (int i = 0; i < 4; i++) {
         this.vertices.add(a[i]);
      }

      for (int i = 0; i < 4; i++) {
         this.vertices.add(b[i]);
      }
   }

   private int size() {
      return this.vertices.size() / 11;
   }

   float[] data() {
      return this.vertices.toFloatArray();
   }

   ManaSealMesh upload(String label) {
      ByteBuffer bytes = MemoryUtil.memAlloc(this.vertices.size() * 4).order(ByteOrder.nativeOrder());

      try {
         bytes.asFloatBuffer().put(this.vertices.elements(), 0, this.vertices.size());
         this.gpu = RenderSystem.getDevice().createBuffer(() -> label, 32, bytes);
      } finally {
         MemoryUtil.memFree(bytes);
         this.vertices.clear();
         this.vertices.trim();
      }

      return this;
   }

   @Override
   public void close() {
      this.gpu.close();
   }
}
