package com.blockclover.client.magic.vfx;

import com.blockclover.magic.CloverMoveCore;
import org.joml.Matrix4fc;
import org.joml.Vector3d;

final class MimosaWakeFrame {
   private MimosaWakeFrame() {
   }

   static CloverMoveCore.Frame atEye(double[] offset, Vector3d eye, Vector3d right, Vector3d up, Vector3d forward, Matrix4fc projection) {
      double depth = offset[2];
      double side = -offset[0] * 0.86 / Math.abs(projection.m00());
      double height = offset[1] * 1.35 / Math.abs(projection.m11());
      return new CloverMoveCore.Frame(
         new double[]{
            eye.x + right.x * side + up.x * height + forward.x * depth,
            eye.y + right.y * side + up.y * height + forward.y * depth,
            eye.z + right.z * side + up.z * height + forward.z * depth
         },
         new double[]{right.x, right.y, right.z},
         new double[]{up.x, up.y, up.z},
         new double[]{forward.x, forward.y, forward.z}
      );
   }
}
