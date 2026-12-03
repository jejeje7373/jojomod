package com.jojo.mod.client.camera;

public final class VampireWeakUltimateCameraConfig {
   public static final VampireWeakUltimateCameraConfig.Values VALUES = new VampireWeakUltimateCameraConfig.Values(
      0.0,
      0.12,
      new VampireWeakUltimateCameraConfig.HeadShot(150.0, 0.72, 0.48, 0.45, -0.72),
      new VampireWeakUltimateCameraConfig.BodyShot(-90.0, 3.2, 1.28, 0.52, 0.98),
      new VampireWeakUltimateCameraConfig.BodyShot(180.0, 3.45, 1.48, 0.54, 1.02),
      new VampireWeakUltimateCameraConfig.BodyShot(315.0, 3.05, 0.48, 0.56, 0.88),
      new VampireWeakUltimateCameraConfig.HeadShot(325.0, 0.92, 0.04, 0.05, 0.0),
      new VampireWeakUltimateCameraConfig.HeadShot(35.0, 1.02, 0.06, 0.07, 0.0),
      new VampireWeakUltimateCameraConfig.TorsoPositionShot(180.0, 4.15, -4.58, 1.02),
      new VampireWeakUltimateCameraConfig.Shake(0.34, 0.8, 1.3)
   );

   private VampireWeakUltimateCameraConfig() {
   }

   public static VampireWeakUltimateCameraConfig.Values values() {
      return VALUES;
   }

   public static record BodyShot(double orbitDegrees, double distance, double cameraHeight, double focusCasterTargetBlend, double focusHeight) {
   }

   public static record HeadShot(double orbitDegrees, double distance, double height, double lookAhead, double lookHeightOffset) {
   }

   public static record Shake(double barrageHit, double majorHit, double iceShatter) {
   }

   public static record TorsoPositionShot(double orbitDegrees, double distance, double cameraHeight, double focusHeight) {
   }

   public static record Values(
      double introBlendTicks,
      double wallPadding,
      VampireWeakUltimateCameraConfig.HeadShot cut1,
      VampireWeakUltimateCameraConfig.BodyShot cut2,
      VampireWeakUltimateCameraConfig.BodyShot cut3,
      VampireWeakUltimateCameraConfig.BodyShot cut4,
      VampireWeakUltimateCameraConfig.HeadShot cut5,
      VampireWeakUltimateCameraConfig.HeadShot cut6,
      VampireWeakUltimateCameraConfig.TorsoPositionShot cut7,
      VampireWeakUltimateCameraConfig.Shake shake
   ) {
   }
}
