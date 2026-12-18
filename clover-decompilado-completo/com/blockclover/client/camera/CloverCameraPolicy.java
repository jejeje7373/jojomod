package com.blockclover.client.camera;

public final class CloverCameraPolicy {
   public static final double ZOOM_IN_SECONDS = 0.3;
   public static final double ZOOM_OUT_SECONDS = 0.32;
   public static final double HEAD_HIDE_EASE = 0.72;
   public static final double MAX_CONVERGE_YAW_DEGREES = 120.0;
   public static final double MAX_CONVERGE_PITCH_DEGREES = 85.0;
   public static final double MAX_LOOK_PRESERVE_SHIFT_SQ = 16.0;
   private static final double SETTLED_EPSILON = 1.0E-6;
   private static final double MIN_CONVERGE_SPAN = 0.05;

   private CloverCameraPolicy() {
   }

   public static CloverCameraPolicy.Perspective enforceOutsideTask(CloverCameraPolicy.Perspective current, boolean spectator) {
      if (spectator) {
         return current;
      } else {
         return current == CloverCameraPolicy.Perspective.FIRST ? CloverCameraPolicy.Perspective.BACK : current;
      }
   }

   public static CloverCameraPolicy.Perspective toggle(CloverCameraPolicy.Perspective current, boolean taskLocked, boolean spectator) {
      if (spectator) {
         return switch (current) {
            case FIRST -> CloverCameraPolicy.Perspective.BACK;
            case BACK -> CloverCameraPolicy.Perspective.FRONT;
            case FRONT -> CloverCameraPolicy.Perspective.FIRST;
         };
      } else if (taskLocked) {
         return current;
      } else {
         return current == CloverCameraPolicy.Perspective.BACK ? CloverCameraPolicy.Perspective.FRONT : CloverCameraPolicy.Perspective.BACK;
      }
   }

   public static double stepZoom(double current, boolean targetIn, double dt) {
      double clamped = Math.clamp(current, 0.0, 1.0);
      if (!(dt <= 0.0) && Double.isFinite(dt)) {
         double delta = targetIn ? dt / 0.3 : -dt / 0.32;
         return Math.clamp(clamped + delta, 0.0, 1.0);
      } else {
         return clamped;
      }
   }

   public static double ease(double zoom) {
      double t = Math.clamp(zoom, 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   public static boolean hidesLocalPlayer(double easedZoom) {
      return easedZoom >= 0.72;
   }

   public static boolean settledFirstPerson(double zoom, boolean taskActive) {
      return taskActive && zoom >= 0.999999;
   }

   public static boolean transitioning(double zoom, boolean taskActive) {
      return zoom > 1.0E-6 && !settledFirstPerson(zoom, taskActive);
   }

   public static CloverCameraPolicy.Perspective restorePerspective(CloverCameraPolicy.Perspective saved, boolean spectator) {
      return enforceOutsideTask(saved == null ? CloverCameraPolicy.Perspective.BACK : saved, spectator);
   }

   public static double clampConvergenceDelta(double deltaDegrees, double maxAbsDegrees) {
      return Double.isFinite(deltaDegrees) && Double.isFinite(maxAbsDegrees) && !(maxAbsDegrees <= 0.0)
         ? Math.clamp(deltaDegrees, -maxAbsDegrees, maxAbsDegrees)
         : 0.0;
   }

   public static double convergenceStep(double prevEased, double nextEased, double startEased) {
      if (Double.isFinite(prevEased) && Double.isFinite(nextEased) && Double.isFinite(startEased)) {
         double remaining = 1.0 - Math.clamp(startEased, 0.0, 1.0);
         if (remaining < 0.05) {
            return 0.0;
         } else {
            double delta = Math.clamp(nextEased, 0.0, 1.0) - Math.clamp(prevEased, 0.0, 1.0);
            return delta <= 0.0 ? 0.0 : Math.clamp(delta / remaining, 0.0, 1.0);
         }
      } else {
         return 0.0;
      }
   }

   public static boolean preservesLookCorrection(boolean relativeYRot, boolean relativeXRot, double moveDistanceSq) {
      return relativeYRot && relativeXRot && Double.isFinite(moveDistanceSq) && moveDistanceSq >= 0.0 && moveDistanceSq < 16.0;
   }

   public static enum Perspective {
      FIRST,
      BACK,
      FRONT;
   }
}
