package com.blockclover.client.camera;

public final class CloverCameraMath {
   public static final int DEFAULT_TILT_DEGREES = 23;
   public static final int MAX_TILT_DEGREES = 35;
   public static final float VANILLA_DISTANCE = 4.0F;
   public static final float DEFAULT_DISTANCE = 4.5F;
   public static final float MIN_DISTANCE = 1.0F;
   public static final float MAX_DISTANCE = 8.0F;
   public static final double MAX_SHOULDER_SHIFT = 1.5;
   public static final double MAX_HEIGHT = 1.5;
   static final double KEEP_AHEAD = 0.5;
   static final double KEEP_BEHIND = 2.5;
   static final double KEEP_SIDE = 0.2;
   static final double KEEP_OVER = 0.9;
   public static final double SHAKE_SECONDS = 0.35;
   public static final double SHAKE_DECAY = 0.09;
   public static final double SHAKE_BLOCKS = 0.06;

   private CloverCameraMath() {
   }

   public static float cameraPitch(float playerPitch, float tiltDegrees) {
      float p = Math.clamp(playerPitch, -90.0F, 90.0F);
      float t = Math.clamp(tiltDegrees, 0.0F, 35.0F);
      float weight = p < 0.0F ? 1.0F + p / 90.0F : 1.0F - p / 90.0F;
      return Math.clamp(p + t * weight, -90.0F, 90.0F);
   }

   public static float distance(float nativeDistance, float settingBlocks) {
      return nativeDistance * Math.clamp(settingBlocks, 1.0F, 8.0F) / 4.0F;
   }

   public static double cameraRise(double distance, double height) {
      return Math.clamp(height, 0.0, 1.5) * Math.clamp(distance / 4.5, 0.0, 1.0);
   }

   public static double heightTilt(double height) {
      return 4.0 * Math.clamp(height, 0.0, 1.5);
   }

   public static double shakeAmplitude(double strength, double setting) {
      return Math.clamp(strength, 0.0, 2.0) * 0.06 * Math.clamp(setting, 0.0, 2.0);
   }

   public static double shakeLeft(double t, double amplitude) {
      return shakeLeft(t, amplitude, 0.35);
   }

   public static double shakeLeft(double t, double amplitude, double seconds) {
      return !(t < 0.0) && !(t >= seconds) && !(amplitude <= 0.0) ? amplitude * Math.exp(-t / (0.09 * seconds / 0.35)) * (1.0 - t / seconds) : 0.0;
   }

   public static double[] shake(double t, double amplitude, double seed) {
      return shake(t, amplitude, seed, 0.35);
   }

   public static double[] shake(double t, double amplitude, double seed, double seconds) {
      double e = shakeLeft(t, amplitude, seconds);
      return e == 0.0
         ? new double[]{0.0, 0.0}
         : new double[]{e * Math.sin(144.51326206513048 * t + seed), 0.75 * e * Math.sin(194.77874452256717 * t + 1.7 * seed + 1.3)};
   }

   public static int crosshairPixels(int guiScale, int percent) {
      if (guiScale * percent % 100 == 0) {
         return 15 * (guiScale * percent / 100);
      } else {
         double exact = 15.0 * guiScale * percent / 100.0;
         return Math.max(7, 2 * (int)Math.round((exact - 1.0) / 2.0) + 1);
      }
   }

   public static float lensPitch(float boomPitch, double height) {
      float poleWeight = Math.clamp((90.0F - Math.abs(boomPitch)) / 15.0F, 0.0F, 1.0F);
      return boomPitch + poleWeight * (float)heightTilt(height);
   }

   public static double nudge(double current, int steps, double spacing, double min, double max) {
      if (steps == 0) {
         return current;
      } else {
         double start = steps > 0 ? Math.floor(current / spacing) : Math.ceil(current / spacing);
         return Math.clamp((start + steps) * spacing, min, max);
      }
   }

   public static boolean keepsFacing(double x, double top, double z, double cx, double cy, double cz, float yaw, float pitch, double halfWidth) {
      double fx = -Math.sin(Math.toRadians(yaw));
      double fz = Math.cos(Math.toRadians(yaw));
      double depth = x * fx + z * fz;
      double ahead = (x - cx) * fx + (z - cz) * fz;
      double furthestAhead = ahead + halfWidth * (Math.abs(fx) + Math.abs(fz));
      double over = cy - Math.tan(Math.toRadians(pitch)) * ahead - top;
      return furthestAhead > 0.0 && depth <= 0.5 && depth >= -2.5 && Math.abs((x - cx) * fz - (z - cz) * fx) <= halfWidth + 0.2 && over <= 0.9;
   }

   public static float turn(float from, float to, float rate) {
      float d = (to - from) % 360.0F;
      if (d >= 180.0F) {
         d -= 360.0F;
      }

      if (d < -180.0F) {
         d += 360.0F;
      }

      return from + d * rate;
   }

   public static double[] smoothDamp(double value, double velocity, double target, double time, double dt) {
      double omega = 2.0 / time;
      double x = omega * dt;
      double exp = 1.0 / (1.0 + x + 0.48 * x * x + 0.235 * x * x * x);
      double change = value - target;
      double temp = (velocity + omega * change) * dt;
      return new double[]{target + (change + temp) * exp, (velocity - omega * temp) * exp};
   }
}
