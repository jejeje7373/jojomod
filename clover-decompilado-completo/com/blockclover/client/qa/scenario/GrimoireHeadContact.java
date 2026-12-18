package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.book.CloverBookInk;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class GrimoireHeadContact {
   static final float MIN_X = -4.0F;
   static final float MAX_X = 4.0F;
   static final float MIN_Y = 24.0F;
   static final float MAX_Y = 32.0F;
   static final float MIN_Z = -4.0F;
   static final float MAX_Z = 4.0F;

   private GrimoireHeadContact() {
   }

   static double clearance(Matrix4f head, CloverBookInk.Mesh book) {
      Matrix4f inverse = new Matrix4f(head).invert();
      Vector3f[] points = new Vector3f[]{new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
      Vector3f edge = new Vector3f();
      Vector3f next = new Vector3f();
      Vector3f axis = new Vector3f();
      float worst = Float.POSITIVE_INFINITY;
      float[] data = book.data();

      for (int face = 0; face < book.vertices(); face += 4) {
         for (int i = 0; i < 4; i++) {
            int j = 6 * (face + i);
            inverse.transformPosition(points[i].set(data[j], data[j + 1], data[j + 2]));
            points[i].y -= 28.0F;
         }

         float gap = Math.max(interval(points, 1.0F, 0.0F, 0.0F), Math.max(interval(points, 0.0F, 1.0F, 0.0F), interval(points, 0.0F, 0.0F, 1.0F)));
         if (!(gap >= worst)) {
            points[1].sub(points[0], edge);
            points[2].sub(points[0], next);
            edge.cross(next, axis);
            if (!(axis.lengthSquared() < 1.0E-10F)) {
               gap = Math.max(gap, interval(points, axis.x, axis.y, axis.z));

               for (int i = 0; i < 4 && gap < worst; i++) {
                  points[(i + 1) % 4].sub(points[i], edge);
                  gap = Math.max(gap, interval(points, 0.0F, edge.z, -edge.y));
                  gap = Math.max(gap, interval(points, -edge.z, 0.0F, edge.x));
                  gap = Math.max(gap, interval(points, edge.y, -edge.x, 0.0F));
               }

               worst = Math.min(worst, gap);
            }
         }
      }

      head.getScale(axis);
      return worst * Math.min(axis.x, Math.min(axis.y, axis.z));
   }

   private static float interval(Vector3f[] points, float x, float y, float z) {
      float length = (float)Math.sqrt(x * x + y * y + z * z);
      if (length < 1.0E-6F) {
         return Float.NEGATIVE_INFINITY;
      } else {
         float lo = Float.POSITIVE_INFINITY;
         float hi = Float.NEGATIVE_INFINITY;

         for (Vector3f point : points) {
            float dot = x * point.x + y * point.y + z * point.z;
            lo = Math.min(lo, dot);
            hi = Math.max(hi, dot);
         }

         float radius = 4.0F * (Math.abs(x) + Math.abs(y) + Math.abs(z));
         return Math.max(lo - radius, -hi - radius) / length;
      }
   }
}
