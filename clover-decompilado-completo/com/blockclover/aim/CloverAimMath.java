package com.blockclover.aim;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverAimMath {
   public static final double MIN_DISTANCE = 1.5;
   public static final double MAX_LOOK_DEVIATION_DEGREES = 12.0;
   public static final double MAX_DISTANCE = 300.0;
   public static final double MAX_RAY_START_OFFSET = 4.5;
   public static final double NEAR_SHOT = 3.0;
   public static final int LOOK_BACK_TICKS = 8;
   public static final double LOOK_BACK_MAX_STEP = 1.0;
   public static final double LIVE_AIM_DEGREES = 0.5;
   public static final double LIVE_AIM_BLOCKS = 0.25;

   private CloverAimMath() {
   }

   public static float[] rotation(Vec3 direction) {
      double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
      float yaw = (float)Math.toDegrees(Math.atan2(-direction.x, direction.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(direction.y, horizontal)));
      return new float[]{yaw, Math.clamp(pitch, -90.0F, 90.0F)};
   }

   public static Vec3 rayStart(Vec3 camera, Vec3 forward, Vec3 eye) {
      return camera.add(forward.scale(Math.max(0.0, eye.subtract(camera).dot(forward))));
   }

   public static Vec3 converge(@Nullable Vec3 origin, @Nullable Vec3 point, Vec3 fallback) {
      if (point != null && origin != null) {
         Vec3 to = point.subtract(origin);
         double length = to.length();
         if (length >= 1.5 && Double.isFinite(length)) {
            Vec3 direction = to.scale(1.0 / length);
            return fallback.lengthSqr() > 1.0E-12 && direction.dot(fallback.normalize()) < 0.5 ? fallback : direction;
         } else {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   public static Vec3 shotGoal(Vec3 eye, Vec3 rayStart, Vec3 point, double reach, CloverAimMath.Under under) {
      return under != CloverAimMath.Under.TARGET && (under != CloverAimMath.Under.NOTHING || !(point.distanceTo(eye) >= 3.0))
         ? alongRay(rayStart, point, reach)
         : point;
   }

   public static int lookBack(AABB box, Vec3 feet, List<Vec3> past, Vec3 point, double reach, BooleanSupplier clear) {
      AABB now = box.inflate(reach);
      if (now.contains(point)) {
         return 0;
      } else {
         int n = Math.min(8, past.size());

         for (int k = 1; k <= n; k++) {
            Vec3 then = past.get(k - 1);
            if (then == null || !then.isFinite() || then.distanceTo(feet) > k * 1.0) {
               break;
            }

            if (now.move(then.subtract(feet)).contains(point)) {
               return clear.getAsBoolean() ? k : -1;
            }
         }

         return -1;
      }
   }

   public static boolean liveAimMoved(Vec3 eye, @Nullable Vec3 sent, Vec3 goal) {
      if (sent == null) {
         return true;
      } else if (sent.distanceToSqr(goal) > 0.0625) {
         return true;
      } else {
         Vec3 a = sent.subtract(eye);
         Vec3 b = goal.subtract(eye);
         double la = a.length();
         double lb = b.length();
         return la > 1.0E-6 && lb > 1.0E-6 && a.dot(b) / (la * lb) < Math.cos(Math.toRadians(0.5));
      }
   }

   public static Vec3 alongRay(Vec3 rayStart, Vec3 point, double reach) {
      Vec3 view = point.subtract(rayStart);
      double length = view.length();
      return !(length < 1.0E-6) && Double.isFinite(length) ? rayStart.add(view.scale(reach / length)) : point;
   }

   public static boolean consistent(@Nullable Vec3 eye, @Nullable Vec3 point, @Nullable Vec3 look) {
      if (eye != null && point != null && look != null && point.isFinite() && eye.isFinite()) {
         Vec3 to = point.subtract(eye);
         double length = to.length();
         if (length > 300.0 || look.lengthSqr() < 1.0E-12) {
            return false;
         } else {
            return length < 1.5 ? true : to.scale(1.0 / length).dot(look.normalize()) >= Math.cos(Math.toRadians(12.0));
         }
      } else {
         return false;
      }
   }

   public static Vec3 onCrosshair(Vec3 rayStart, Vec3 point, Vec3 eye, double range) {
      if (point.distanceTo(eye) <= range) {
         return point;
      } else {
         Vec3 line = point.subtract(rayStart);
         double length = line.length();
         if (length < 1.0E-9) {
            return point;
         } else {
            Vec3 u = line.scale(1.0 / length);
            Vec3 w = rayStart.subtract(eye);
            double b = u.dot(w);
            double c = w.lengthSqr() - range * range;
            double disc = b * b - c;
            if (disc < 0.0) {
               return point;
            } else {
               double t = -b + Math.sqrt(disc);
               return t <= 0.0 ? point : rayStart.add(u.scale(Math.min(t, length)));
            }
         }
      }
   }

   public static boolean shouldResend(@Nullable Vec3 sent, Vec3 now, Vec3 eye, Vec3 sentOffset, Vec3 offset, int ticksSinceSent, int heartbeatTicks) {
      if (sent != null && ticksSinceSent < heartbeatTicks && !(sentOffset.distanceToSqr(offset) > 1.0E-4)) {
         double distance = Math.max(1.0, now.distanceTo(eye));
         return sent.distanceTo(now) > Math.max(0.01, distance * Math.toRadians(0.1));
      } else {
         return true;
      }
   }

   public static enum Under {
      NOTHING,
      TARGET,
      PASS;
   }
}
