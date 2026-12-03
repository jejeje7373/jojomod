package net.arna.jcraft.common.util.extensions;

import net.minecraft.core.Direction.Axis;
import org.joml.Vector3f;

public final class VecExtensions {
   public static float getComponentAlongAxis(Vector3f vec, Axis axis) {
      return switch (axis) {
         case X -> vec.x();
         case Y -> vec.y();
         case Z -> vec.z();
         default -> throw new IncompatibleClassChangeError();
      };
   }

   private VecExtensions() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
