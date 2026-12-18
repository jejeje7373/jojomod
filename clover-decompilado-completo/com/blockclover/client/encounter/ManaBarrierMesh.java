package com.blockclover.client.encounter;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

final class ManaBarrierMesh implements AutoCloseable {
   private static final int STRIDE = 7;
   private final FloatArrayList vertices = new FloatArrayList();
   private final Vector3f light;
   final GpuBuffer gpu;
   final int solids;
   final int glowEnd;
   final int total;
   private static final int[] QUAD = new int[]{0, 1, 2, 0, 2, 3};

   ManaBarrierMesh(FightPresentation.Gate gate) {
      this.light = new Vector3f(gate.light()).normalize();
      float widthScale = gate.width() / 7.0F;

      for (float[] row : gate.segments()) {
         Vector3f a = new Vector3f(row[0] * widthScale, row[1], row[2]);
         Vector3f b = new Vector3f(row[3] * widthScale, row[4], row[5]);
         this.segment(a, b, row[6] / 32.0F, row[7], row[8]);
      }

      FightPresentation.Motes motes = gate.motes();

      for (int i = 0; i < motes.count(); i++) {
         float x = (fract(i * 0.618034F) - 0.5F) * (gate.width() - 0.75F);
         float z = (fract(i * 0.37F) - 0.5F) * 0.5F;
         float ceiling = arch(gate.veil().outline(), x / widthScale);
         float r = motes.sizePx() / 32.0F;

         for (int face = 0; face < 6; face++) {
            int axis = face / 2;
            Vector3f n = new Vector3f().setComponent(axis, face % 2 == 0 ? r : -r);
            Vector3f u = new Vector3f().setComponent((axis + 1) % 3, r);
            Vector3f v = new Vector3f().setComponent((axis + 2) % 3, r);

            for (int bit : QUAD) {
               Vector3f p = corner(n, u, v, bit);
               this.vertex(p, 1, x, z, ceiling + i * 8.0F);
            }
         }
      }

      this.solids = this.count();
      FightPresentation.Glow glow = gate.groundGlow();

      for (int bit : QUAD) {
         this.vertex(
            new Vector3f((bit < 2 ? -1 : 1) * glow.halfWidth() * 1.7F, 0.01F, (bit != 0 && bit != 3 ? 1 : -1) * glow.halfDepth() * 1.7F), 2, 0.0F, 0.0F, 0.0F
         );
      }

      this.glowEnd = this.count();
      float[][] outline = gate.veil().outline();

      for (int i = 1; i < outline.length - 1; i++) {
         for (int index : new int[]{0, i, i + 1}) {
            float[] pt = outline[index];
            this.vertex(new Vector3f(pt[0] * widthScale, pt[1], 0.0F), 3, 0.0F, 0.0F, 0.0F);
         }
      }

      this.total = this.count();
      ByteBuffer bytes = MemoryUtil.memAlloc(this.vertices.size() * 4).order(ByteOrder.nativeOrder());

      try {
         bytes.asFloatBuffer().put(this.vertices.elements(), 0, this.vertices.size());
         this.gpu = RenderSystem.getDevice().createBuffer(() -> "Personal fight mana gate", 32, bytes);
      } finally {
         MemoryUtil.memFree(bytes);
         this.vertices.clear();
         this.vertices.trim();
      }
   }

   private static Vector3f corner(Vector3f center, Vector3f u, Vector3f v, int bit) {
      return new Vector3f(center).fma(bit < 2 ? -1.0F : 1.0F, u).fma(bit != 0 && bit != 3 ? 1.0F : -1.0F, v);
   }

   private void segment(Vector3f a, Vector3f b, float half, float tone, float strand) {
      float middle = (a.y + b.y) * 0.5F;
      Vector3f direction = new Vector3f(b).sub(a).normalize();
      Vector3f u = direction.cross(0.0F, 0.0F, 1.0F, new Vector3f());
      if (u.lengthSquared() < 1.0E-6) {
         u.set(1.0F, 0.0F, 0.0F);
      }

      u.normalize();
      Vector3f v = direction.cross(u, new Vector3f());
      Vector3f center = new Vector3f(a).lerp(b, 0.5F);
      Vector3f[] axes = new Vector3f[]{u.mul(half), v.mul(half), direction.mul(a.distance(b) * 0.5F + half)};

      for (int side = 0; side < 6; side++) {
         int axis = side / 2;
         Vector3f n = new Vector3f(axes[axis]).mul(side % 2 == 0 ? 1.0F : -1.0F);
         Vector3f face = new Vector3f(center).add(n);
         float shade = n.normalize().dot(this.light) > 0.25F ? tone + 1.0F : tone;

         for (int bit : QUAD) {
            this.vertex(corner(face, axes[(axis + 1) % 3], axes[(axis + 2) % 3], bit), 0, shade, middle, strand);
         }
      }
   }

   private int count() {
      return this.vertices.size() / 7;
   }

   private void vertex(Vector3f pt, int kind, float a, float b, float c) {
      this.vertices.add(pt.x);
      this.vertices.add(pt.y);
      this.vertices.add(pt.z);
      this.vertices.add(kind);
      this.vertices.add(a);
      this.vertices.add(b);
      this.vertices.add(c);
   }

   private static float fract(float n) {
      return n - (float)Math.floor(n);
   }

   private static float arch(float[][] outline, float x) {
      for (int i = 1; i < outline.length; i++) {
         float[] a = outline[i - 1];
         float[] b = outline[i];
         if (a[0] != b[0] && x >= Math.min(a[0], b[0]) && x <= Math.max(a[0], b[0])) {
            return a[1] + (b[1] - a[1]) * (x - a[0]) / (b[0] - a[0]);
         }
      }

      return 0.0F;
   }

   @Override
   public void close() {
      this.gpu.close();
   }
}
