package com.blockclover.client.character;

import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

final class CharacterOutlineBounds {
   private static final Vector4f CORNER = new Vector4f();
   private float x0;
   private float y0;
   private float z0;
   private float x1;
   private float y1;
   private float z1;

   void reset() {
      this.x0 = this.y0 = this.z0 = Float.POSITIVE_INFINITY;
      this.x1 = this.y1 = this.z1 = Float.NEGATIVE_INFINITY;
   }

   void include(float x, float y, float z) {
      this.x0 = Math.min(this.x0, x);
      this.y0 = Math.min(this.y0, y);
      this.z0 = Math.min(this.z0, z);
      this.x1 = Math.max(this.x1, x);
      this.y1 = Math.max(this.y1, y);
      this.z1 = Math.max(this.z1, z);
   }

   void includePosed(float[] positionsAndNormals) {
      float lx0 = this.x0;
      float ly0 = this.y0;
      float lz0 = this.z0;
      float lx1 = this.x1;
      float ly1 = this.y1;
      float lz1 = this.z1;
      int i = 0;

      for (int n = positionsAndNormals.length; i < n; i += 6) {
         float x = positionsAndNormals[i];
         float y = positionsAndNormals[i + 1];
         float z = positionsAndNormals[i + 2];
         if (x < lx0) {
            lx0 = x;
         }

         if (x > lx1) {
            lx1 = x;
         }

         if (y < ly0) {
            ly0 = y;
         }

         if (y > ly1) {
            ly1 = y;
         }

         if (z < lz0) {
            lz0 = z;
         }

         if (z > lz1) {
            lz1 = z;
         }
      }

      this.x0 = lx0;
      this.y0 = ly0;
      this.z0 = lz0;
      this.x1 = lx1;
      this.y1 = ly1;
      this.z1 = lz1;
   }

   @Nullable
   static int[] screenRect(CharacterOutlineBounds[] bounds, int boxes, Matrix4fc clip, int w, int h, int pad) {
      float minX = Float.MAX_VALUE;
      float minY = Float.MAX_VALUE;
      float maxX = -Float.MAX_VALUE;
      float maxY = -Float.MAX_VALUE;

      for (int b = 0; b < boxes; b++) {
         CharacterOutlineBounds box = bounds[b];
         if (box.x0 > box.x1) {
            return new int[]{0, 0, w, h};
         }

         for (int corner = 0; corner < 8; corner++) {
            CORNER.set((corner & 1) == 0 ? box.x0 : box.x1, (corner & 2) == 0 ? box.y0 : box.y1, (corner & 4) == 0 ? box.z0 : box.z1, 1.0F);
            clip.transform(CORNER);
            if (CORNER.w <= 0.05F) {
               return new int[]{0, 0, w, h};
            }

            float x = (CORNER.x / CORNER.w * 0.5F + 0.5F) * w;
            float y = (CORNER.y / CORNER.w * 0.5F + 0.5F) * h;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
         }
      }

      int x0 = Math.max(0, (int)Math.floor(minX) - pad);
      int y0 = Math.max(0, (int)Math.floor(minY) - pad);
      int x1 = Math.min(w, (int)Math.ceil(maxX) + pad);
      int y1 = Math.min(h, (int)Math.ceil(maxY) + pad);
      return x1 > x0 && y1 > y0 ? new int[]{x0, y0, x1 - x0, y1 - y0} : null;
   }
}
