package com.blockclover.client.magic.book;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class CloverBookViewProjection {
   private static final Matrix4f WORLD = new Matrix4f();

   private CloverBookViewProjection() {
   }

   public static void capture(Matrix4fc projection) {
      WORLD.set(projection);
   }

   public static Matrix4fc worldProjection() {
      return WORLD;
   }
}
