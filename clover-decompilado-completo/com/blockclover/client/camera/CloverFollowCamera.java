package com.blockclover.client.camera;

import com.blockclover.client.config.CloverClientConfig;
import java.util.Arrays;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class CloverFollowCamera {
   static final double PIVOT_TIME = 0.09;
   static final double PIVOT_MAX_LAG = 0.5;
   private static final double PIVOT_SNAP = 2.5;
   static final double IN_TIME = 0.12;
   static final double OUT_TIME = 0.4;
   static final double OUT_HOLD = 0.35;
   private static final double SLIDE_IN_TIME = 0.1;
   private static final double SLIDE_OUT_TIME = 0.4;
   private static final double PROBE = 0.3;
   private static final int PROBE_BLOCKED = 3;
   private static final double WALL_GAP = 0.2;
   private static final double SLIDE_STEP = 0.2;
   private static final double SLIDE_MAX = 3.0;
   private static final double HOP = 1.0;
   private static final double FLOOR_GAP = 0.3;
   private static long lastNanos;
   private static double clock;
   private static double dt;
   @Nullable
   private static Level pivotLevel;
   private static boolean pivotLive;
   private static boolean pivotUsed;
   private static boolean boomLive;
   private static boolean floorLive;
   private static double floorY;
   private static double floorVelocity;
   private static double pivotX;
   private static double pivotY;
   private static double pivotZ;
   private static double pivotVelocity;
   private static double pivotLag;
   private static double curT = 1.0;
   private static double curV;
   private static double boomVelocity;
   private static double slideVelocity;
   private static double holdUntil;
   private static double slideHoldUntil;
   private static float appliedShift;
   private static float appliedLift;
   @Nullable
   private static Vec3 solvedCamera;
   private static boolean previewFrame;

   private CloverFollowCamera() {
   }

   public static void beginFrame() {
      long nanos = System.nanoTime();
      dt = lastNanos == 0L ? 0.0 : Math.clamp((nanos - lastNanos) * 1.0E-9, 0.0, 0.1);
      lastNanos = nanos;
      clock = clock + dt;
      if (!pivotUsed) {
         pivotLive = false;
      }

      if (solvedCamera == null) {
         boomLive = false;
      }

      pivotUsed = false;
      solvedCamera = null;
      appliedShift = 0.0F;
      appliedLift = 0.0F;
   }

   public static Vec3 pivot(Player player, Vec3 pivot) {
      if (!CloverClientConfig.smoothCamera()) {
         pivotLive = false;
         pivotLag = 0.0;
         return pivot;
      } else {
         pivotUsed = true;
         Level level = player.level();
         double dx = pivot.x - pivotX;
         double dz = pivot.z - pivotZ;
         boolean teleported = Math.abs(pivot.y - pivotY) > 2.5 || dx * dx + dz * dz > 25.0;
         pivotX = pivot.x;
         pivotZ = pivot.z;
         if (pivotLive && level == pivotLevel && !teleported) {
            double[] next = CloverCameraMath.smoothDamp(pivotY, pivotVelocity, pivot.y, 0.09, dt);
            pivotY = next[0];
            pivotVelocity = next[1];
            if (Math.abs(pivotY - pivot.y) > 0.5) {
               pivotY = pivot.y + Math.copySign(0.5, pivotY - pivot.y);
            }
         } else {
            pivotLive = true;
            pivotLevel = level;
            pivotY = pivot.y;
            pivotVelocity = 0.0;
            boomLive = false;
         }

         Vec3 out = new Vec3(pivot.x, pivotY, pivot.z);
         if (Math.abs(pivotY - pivot.y) > 1.0E-4 && !CloverCameraOcclusion.free(level, out, 0.1)) {
            pivotY = pivot.y;
            pivotVelocity = 0.0;
            out = pivot;
         }

         pivotLag = pivotY - pivot.y;
         return out;
      }
   }

   public static Vec3 solve(Player player, Vec3 pivot, Vector3fc forward, Vector3fc up, Vector3fc left, double distance) {
      Level level = player.level();
      boolean preview = CloverClientConfig.previewingFraming();
      if (preview != previewFrame) {
         boomLive = false;
         CloverShoulderAim.invalidateFrame();
      }

      previewFrame = preview;
      boolean smooth = CloverClientConfig.smoothCamera();
      Vec3 f = new Vec3(forward.x(), forward.y(), forward.z());
      Vec3 u = new Vec3(up.x(), up.y(), up.z());
      Vec3 r = new Vec3(-left.x(), -left.y(), -left.z());
      double shift = CloverClientConfig.shoulderOffset();
      double lift = CloverCameraMath.cameraRise(distance, CloverClientConfig.cameraHeight());
      Vec3 boom = swingOffFloor(level, player, pivot, f.scale(-distance).add(r.scale(shift)).add(0.0, lift, 0.0), f, u, r);
      CloverFollowCamera.Target target = pullIn(level, player, pivot, boom, u, r);
      if (boomLive && smooth) {
         if (target.t() < curT - 1.0E-4) {
            holdUntil = clock + 0.35;
            spring(target.t(), 0.12);
         } else if (clock >= holdUntil) {
            spring(target.t(), 0.4);
         } else {
            spring(curT, 0.12);
         }

         boolean more = Math.abs(target.v()) > Math.abs(curV) + 1.0E-4 || target.v() * curV < 0.0;
         if (more) {
            slideHoldUntil = clock + 0.35;
         }

         double slideTo = !more && !(clock >= slideHoldUntil) ? curV : target.v();
         double[] next = CloverCameraMath.smoothDamp(curV, slideVelocity, slideTo, more ? 0.1 : 0.4, dt);
         curV = next[0];
         slideVelocity = next[1];
      } else {
         boomLive = true;
         curT = target.t();
         curV = target.v();
         slideVelocity = 0.0;
         boomVelocity = 0.0;
         slideHoldUntil = 0.0;
         holdUntil = 0.0;
      }

      Vec3 camera = pivot.add(boom.scale(curT)).add(0.0, curV, 0.0);
      if (!CloverCameraOcclusion.free(level, camera)) {
         double step = 0.05 / Math.max(0.001, boom.length());
         double out = curT;

         while (
            out < target.t()
               && out - curT < 1.0 / Math.max(0.001, boom.length())
               && !CloverCameraOcclusion.free(level, pivot.add(boom.scale(out)).add(0.0, curV, 0.0))
         ) {
            out += step;
         }

         if (out <= target.t() && out > curT && CloverCameraOcclusion.free(level, pivot.add(boom.scale(out)).add(0.0, curV, 0.0))) {
            curT = out;
         } else {
            while (curT > 0.0 && !CloverCameraOcclusion.free(level, pivot.add(boom.scale(curT)).add(0.0, curV, 0.0))) {
               curT -= step;
            }

            curT = Math.max(0.0, curT);
         }

         boomVelocity = 0.0;
         camera = pivot.add(boom.scale(curT)).add(0.0, curV, 0.0);
      }

      appliedShift = (float)(shift * curT);
      appliedLift = (float)(lift * curT);
      solvedCamera = camera;
      return camera;
   }

   static Vec3 visiblePosition(Player player, Vec3 pivot, Vec3 current, Vec3 goal, Vec3 up, Vec3 right) {
      Vec3 boom = goal.subtract(pivot);
      CloverFollowCamera.Target target = pullIn(player.level(), player, pivot, boom, up, right);
      Vec3 result = pivot.add(boom.scale(target.t)).add(0.0, target.v, 0.0);
      if (current.distanceToSqr(result) > current.distanceToSqr(goal) + 1.0E-8) {
         return current;
      } else {
         if (solvedCamera != null && current.distanceToSqr(solvedCamera) < 1.0E-6) {
            solvedCamera = result;
         }

         return result;
      }
   }

   private static Vec3 swingOffFloor(Level level, Player player, Vec3 pivot, Vec3 boom, Vec3 f, Vec3 u, Vec3 r) {
      if (boom.y >= 0.0) {
         return boom;
      } else {
         Vec3 back = new Vec3(u.x - f.x, 0.0, u.z - f.z);
         if (back.lengthSqr() < 1.0E-6) {
            return boom;
         } else {
            back = back.normalize();
            Vec3 reach = new Vec3(0.0, boom.y - 0.3, 0.0);
            double under = CloverCameraOcclusion.firstHit(level, player, pivot, pivot.add(reach));
            if (under < 0.0) {
               floorLive = false;
               return boom;
            } else {
               double ground = pivot.y - under;
               Vec3 spot = swung(boom, back, r, Math.min(-boom.y, Math.max(0.0, under - 0.3)));

               for (double along = 0.5; along <= 1.0; along += 0.5) {
                  Vec3 above = new Vec3(pivot.x + spot.x * along, pivot.y, pivot.z + spot.z * along);
                  double there = CloverCameraOcclusion.firstHit(level, player, above, above.add(reach));
                  if (there >= 0.0) {
                     ground = Math.max(ground, pivot.y - there);
                  }
               }

               if (floorLive && boomLive && CloverClientConfig.smoothCamera()) {
                  double[] next = CloverCameraMath.smoothDamp(floorY, floorVelocity, ground, 0.09, dt);
                  floorY = next[0];
                  floorVelocity = next[1];
               } else {
                  floorY = ground;
                  floorVelocity = 0.0;
                  floorLive = true;
               }

               double drop = Math.max(0.0, pivot.y - floorY - 0.3);
               return -boom.y <= drop ? boom : swung(boom, back, r, drop);
            }
         }
      }
   }

   private static Vec3 swung(Vec3 boom, Vec3 back, Vec3 r, double drop) {
      if (-boom.y <= drop) {
         return boom;
      } else {
         double side = boom.x * r.x + boom.z * r.z;
         double behind = boom.x * back.x + boom.z * back.z;
         double flat = Math.sqrt(Math.max(behind * behind, boom.lengthSqr() - drop * drop - side * side));
         return back.scale(flat).add(r.scale(side)).add(0.0, -drop, 0.0);
      }
   }

   private static void spring(double target, double time) {
      double[] next = CloverCameraMath.smoothDamp(curT, boomVelocity, target, time, dt);
      curT = Math.clamp(next[0], 0.0, 1.0);
      boomVelocity = next[1];
   }

   private static CloverFollowCamera.Target pullIn(Level level, Player player, Vec3 pivot, Vec3 boom, Vec3 u, Vec3 r) {
      double length = boom.length();
      if (length < 0.001) {
         return new CloverFollowCamera.Target(1.0, 0.0);
      } else {
         Vec3 ideal = pivot.add(boom);
         double first = blockedAt(level, player, pivot, ideal, u, r);
         boolean idealFree = CloverCameraOcclusion.free(level, ideal);
         if (first < 0.0 && idealFree) {
            return new CloverFollowCamera.Target(1.0, 0.0);
         } else {
            if (!idealFree && Math.abs(boom.y) > 0.35) {
               double dir = -Math.signum(boom.y);
               double maxSlide = Math.min(3.0, Math.abs(boom.y) - 0.25);

               for (double v = 0.2; v <= maxSlide + 1.0E-6; v += 0.2) {
                  Vec3 spot = ideal.add(0.0, dir * v, 0.0);
                  if (CloverCameraOcclusion.free(level, spot) && blockedAt(level, player, pivot, spot, u, r) < 0.0) {
                     return new CloverFollowCamera.Target(1.0, dir * v);
                  }
               }
            }

            double stop = first < 0.0 ? length : first - 0.2;
            double t = Math.clamp(stop / length, 0.0, 1.0);
            double step = 0.05 / length;

            while (t > 0.0 && !CloverCameraOcclusion.free(level, pivot.add(boom.scale(t)))) {
               t -= step;
            }

            return new CloverFollowCamera.Target(Math.max(0.0, t), 0.0);
         }
      }
   }

   private static double blockedAt(Level level, Player player, Vec3 pivot, Vec3 to, Vec3 u, Vec3 r) {
      double[] hits = new double[5];
      int n = 0;
      boolean side = false;
      boolean vertical = false;
      Vec3[] offsets = new Vec3[]{Vec3.ZERO, r.scale(0.3), r.scale(-0.3), u.scale(0.3), u.scale(-0.3)};

      for (int i = 0; i < offsets.length; i++) {
         double d = CloverCameraOcclusion.firstHit(level, player, pivot.add(offsets[i]), to.add(offsets[i]));
         if (!(d < 0.0)) {
            hits[n++] = d;
            side |= i == 1 || i == 2;
            vertical |= i == 3 || i == 4;
         }
      }

      if (n >= 3 && side && vertical) {
         Arrays.sort(hits, 0, n);
         return hits[2];
      } else {
         return -1.0;
      }
   }

   public static void reset() {
      pivotLevel = null;
      pivotLive = false;
      boomLive = false;
      solvedCamera = null;
      previewFrame = false;
   }

   static boolean previewing() {
      return previewFrame || CloverClientConfig.previewingFraming();
   }

   public static void overrideSolved(Vec3 position) {
      solvedCamera = position;
   }

   public static boolean owns(Camera camera) {
      Vec3 solved = solvedCamera;
      return solved != null && camera.position().distanceToSqr(solved) < 1.0E-6;
   }

   public static double[] state() {
      return new double[]{curT, curV, pivotLag, appliedShift, appliedLift};
   }

   private record Target(double t, double v) {
   }
}
