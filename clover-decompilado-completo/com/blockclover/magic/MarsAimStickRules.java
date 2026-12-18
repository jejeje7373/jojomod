package com.blockclover.magic;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class MarsAimStickRules {
   public static final int HOLD_TICKS = 6;
   public static final double OFF_MARGIN = 1.0;
   public static final double GLIDE_STEP = 0.5;
   public static final double GLIDE_SHARE = 0.25;

   private MarsAimStickRules() {
   }

   public static MarsAimStickRules.State step(
      @Nullable MarsAimStickRules.State was, @Nullable MarsAimStickRules.Body seen, Vec3 point, @Nullable MarsAimStickRules.Body held, Vec3 rayFrom, Vec3 rayTo
   ) {
      if (seen != null) {
         return new MarsAimStickRules.State(seen.id(), point.subtract(seen.feet()), 0, point, false);
      } else {
         if (was != null && was.target() >= 0 && held != null && held.id() == was.target()) {
            int off = rayGap(rayFrom, rayTo, held.box()) > 1.0 ? was.off() + 1 : 0;
            if (off < 6) {
               return new MarsAimStickRules.State(was.target(), was.offset(), off, held.feet().add(was.offset()), false);
            }
         }

         if (was != null && (was.target() >= 0 || was.gliding())) {
            Vec3 to = point.subtract(was.point());
            double d = to.length();
            double move = Math.max(0.5, 0.25 * d);
            return d <= move
               ? new MarsAimStickRules.State(-1, Vec3.ZERO, 0, point, false)
               : new MarsAimStickRules.State(-1, Vec3.ZERO, 0, was.point().add(to.scale(move / d)), true);
         } else {
            return new MarsAimStickRules.State(-1, Vec3.ZERO, 0, point, false);
         }
      }
   }

   public static double rayGap(Vec3 from, Vec3 to, AABB box) {
      Vec3 dir = to.subtract(from);
      double len = dir.length();
      Vec3 c = box.getCenter();
      Vec3 q = from;
      if (len > 1.0E-6) {
         dir = dir.scale(1.0 / len);
         q = from.add(dir.scale(Math.max(0.0, c.subtract(from).dot(dir))));
      }

      double dx = Math.max(0.0, Math.max(box.minX - q.x, q.x - box.maxX));
      double dy = Math.max(0.0, Math.max(box.minY - q.y, q.y - box.maxY));
      double dz = Math.max(0.0, Math.max(box.minZ - q.z, q.z - box.maxZ));
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   public record Body(int id, Vec3 feet, AABB box) {
   }

   public record State(int target, Vec3 offset, int off, Vec3 point, boolean gliding) {
   }
}
