package com.blockclover.client.ceremony;

import com.blockclover.client.character.SceneNpcMotion;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class CeremonyPortraitSurface {
   private static final int INPUT = 9;
   private static final int OUTPUT = 10;
   private static final float EPSILON = 1.0E-6F;
   private static final float[] SPINE = SceneNpcMotion.spineHeights();
   private static final float[][] CUTS = new float[][]{
      new float[0],
      torsoCuts(),
      {16.0F, 17.0F, 18.0F, 19.0F, 20.0F},
      {16.0F, 17.0F, 18.0F, 19.0F, 20.0F},
      {4.0F, 5.0F, 6.0F, 7.0F, 8.0F},
      {4.0F, 5.0F, 6.0F, 7.0F, 8.0F}
   };
   private final boolean crowd;
   private float[] output;
   private int length;

   private CeremonyPortraitSurface(int points, boolean crowd) {
      this.crowd = crowd;
      this.output = new float[Math.max(60, points * 10 * 2)];
   }

   private static float[] torsoCuts() {
      ArrayList<Float> values = new ArrayList<>();
      values.add(SPINE[0]);

      for (int i = 1; i < SPINE.length; i++) {
         float delta = SPINE[i] - SPINE[i - 1];
         int steps = (int)Math.ceil(delta);

         for (int k = 1; k <= steps; k++) {
            values.add(SPINE[i - 1] + k * delta / steps);
         }
      }

      float[] result = new float[values.size()];

      for (int i = 0; i < result.length; i++) {
         result[i] = values.get(i);
      }

      return result;
   }

   static float[] cut(float[] rows, int count) {
      return cut(rows, count, false);
   }

   static float[] cut(float[] rows, int count, boolean crowd) {
      CeremonyPortraitSurface result = new CeremonyPortraitSurface(count, crowd);

      for (int i = 0; i < count; i += 4) {
         float[][] quad = new float[4][];

         for (int k = 0; k < 4; k++) {
            quad[k] = Arrays.copyOfRange(rows, (i + k) * 9, (i + k + 1) * 9);
         }

         result.cutFace(List.of(quad[0], quad[1], quad[2]));
         if (!Arrays.equals(quad[2], quad[3])) {
            result.cutFace(List.of(quad[0], quad[2], quad[3]));
         }
      }

      return Arrays.copyOf(result.output, result.length);
   }

   private static float height(float[] v) {
      return 24.0F - 16.0F * v[1];
   }

   private void cutFace(List<float[]> triangle) {
      int limb = (int)triangle.getFirst()[8];
      List<List<float[]>> pieces = List.of(triangle);

      for (float height : this.crowd && limb == 1 ? SPINE : CUTS[limb]) {
         List<List<float[]>> next = new ArrayList<>();

         for (List<float[]> polygon : pieces) {
            split(polygon, height, next);
         }

         pieces = next;
      }

      for (List<float[]> poly : pieces) {
         for (int i = 1; i + 1 < poly.size(); i++) {
            this.emit(poly.getFirst(), limb);
            this.emit(poly.get(i), limb);
            this.emit(poly.get(i + 1), limb);
         }
      }
   }

   private static void split(List<float[]> face, float plane, List<List<float[]>> out) {
      boolean above = false;
      boolean below = false;

      for (float[] v : face) {
         above |= height(v) > plane + 1.0E-6F;
         below |= height(v) < plane - 1.0E-6F;
      }

      if (above && below) {
         ArrayList<float[]> high = new ArrayList<>();
         ArrayList<float[]> low = new ArrayList<>();

         for (int i = 0; i < face.size(); i++) {
            float[] a = face.get(i);
            float[] b = face.get((i + 1) % face.size());
            float da = height(a) - plane;
            float db = height(b) - plane;
            if (da >= -1.0E-6F) {
               high.add(a);
            }

            if (da <= 1.0E-6F) {
               low.add(a);
            }

            if (da > 1.0E-6F && db < -1.0E-6F || db > 1.0E-6F && da < -1.0E-6F) {
               float fraction = da / (da - db);
               float[] edge = new float[9];

               for (int c = 0; c < 9; c++) {
                  edge[c] = a[c] + fraction * (b[c] - a[c]);
               }

               high.add(edge);
               low.add(edge);
            }
         }

         out.add(high);
         out.add(low);
      } else {
         out.add(face);
      }
   }

   private void emit(float[] v, int limb) {
      if (this.length + 10 > this.output.length) {
         this.output = Arrays.copyOf(this.output, 2 * this.output.length);
      }

      System.arraycopy(v, 0, this.output, this.length, 9);
      float y = height(v);
      float band = 0.0F;
      if (limb == 1) {
         int station = 0;

         while (station < SPINE.length - 2 && y > SPINE[station + 1]) {
            station++;
         }

         band = 11 + station + Math.clamp((y - SPINE[station]) / (SPINE[station + 1] - SPINE[station]), 0.0F, 1.0F);
      } else if (limb >= 2) {
         band = Math.clamp(((limb < 4 ? 20 : 8) - y) * 0.25F, 0.0F, 1.0F);
      }

      this.output[this.length + 9] = band;
      this.length += 10;
   }
}
