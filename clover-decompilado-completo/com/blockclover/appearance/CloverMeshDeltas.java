package com.blockclover.appearance;

import com.google.gson.JsonObject;
import java.util.Base64;

final class CloverMeshDeltas {
   private final byte[] data;
   private final int[] previous;
   private final int count;
   private final int scale;
   private int cursor;

   CloverMeshDeltas(JsonObject field, int vectorSize) {
      int width = field.get("width").getAsBigDecimal().intValueExact();
      this.count = field.get("count").getAsBigDecimal().intValueExact();
      this.scale = field.get("scale").getAsBigDecimal().intValueExact();
      boolean valid = vectorSize == 0 ? (width == 9 || width == 12) && this.scale == 1 : width == vectorSize;
      if (valid && this.scale > 0 && this.count > 0) {
         this.data = Base64.getDecoder().decode(field.get("clover_deltas_v1").getAsString());
         if (this.count > this.data.length / width) {
            throw new IllegalArgumentException("Truncated poly_mesh data");
         } else {
            this.previous = new int[width];
         }
      } else {
         throw new IllegalArgumentException("Invalid poly_mesh dimensions");
      }
   }

   int count() {
      return this.count;
   }

   private int next(int component) {
      int value = 0;

      for (int shift = 0; shift <= 28; shift += 7) {
         if (this.cursor == this.data.length) {
            throw new IllegalArgumentException("Truncated poly_mesh delta");
         }

         int b = Byte.toUnsignedInt(this.data[this.cursor++]);
         if (shift == 28 && b > 15) {
            break;
         }

         value |= (b & 127) << shift;
         if (b < 128) {
            return this.previous[component] = this.previous[component] + (value >>> 1 ^ -(value & 1));
         }
      }

      throw new IllegalArgumentException("Invalid poly_mesh delta");
   }

   int[][] face() {
      int[][] corners = new int[this.previous.length / 3][3];

      for (int i = 0; i < corners.length; i++) {
         for (int j = 0; j < 3; j++) {
            corners[i][j] = this.next(3 * i + j);
         }
      }

      return corners;
   }

   double[][] vectors() {
      double[][] rows = new double[this.count][this.previous.length];

      for (double[] row : rows) {
         for (int j = 0; j < row.length; j++) {
            row[j] = (double)this.next(j) / this.scale;
         }
      }

      this.checkEnd();
      return rows;
   }

   void checkEnd() {
      if (this.cursor != this.data.length) {
         throw new IllegalArgumentException("Trailing poly_mesh data");
      }
   }
}
