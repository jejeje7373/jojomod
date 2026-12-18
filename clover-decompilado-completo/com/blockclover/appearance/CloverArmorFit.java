package com.blockclover.appearance;

import java.util.Map;

public final class CloverArmorFit {
   public static final int FIT_NONE = 0;
   public static final int FIT_ARMOR = 1;
   public static final int FIT_ARMS = 2;
   public static final int FIT_LEGS = 4;
   private static final Map<String, CloverArmorFit.Region> FIT = Map.of(
      "bipedBody",
      new CloverArmorFit.Region(0.0, 4.0, 2.0, 2.0, 4.2, 2.2, 2.2),
      "bipedRightArm",
      new CloverArmorFit.Region(6.0, 2.0, 2.0, 2.0, 2.34, 2.34, 2.34),
      "bipedLeftArm",
      new CloverArmorFit.Region(-6.0, 2.0, 2.0, 2.0, 2.34, 2.34, 2.34),
      "bipedRightLeg",
      new CloverArmorFit.Region(2.0, 2.0, 2.0, 2.0, 2.28, 2.45, 2.45),
      "bipedLeftLeg",
      new CloverArmorFit.Region(-2.0, 2.0, 2.0, 2.0, 2.28, 2.45, 2.45)
   );
   private static final Map<String, CloverArmorFit.Region> LIMB_FIT = Map.of(
      "bipedRightArm",
      new CloverArmorFit.Region(6.0, 2.0, 2.0, 2.0, 2.08, 2.08, 2.08),
      "bipedLeftArm",
      new CloverArmorFit.Region(-6.0, 2.0, 2.0, 2.0, 2.08, 2.08, 2.08),
      "bipedRightLeg",
      new CloverArmorFit.Region(2.0, 2.0, 2.0, 2.0, 2.28, 2.32, 2.32),
      "bipedLeftLeg",
      new CloverArmorFit.Region(-2.0, 2.0, 2.0, 2.0, 2.28, 2.32, 2.32)
   );
   public static final double BODY_ARM_CLEAR_MIN_Y = 12.5;
   public static final double BODY_ARM_CLEAR_AX = 4.1;
   public static final double BODY_ARM_CLEAR_BX = 4.35;
   public static final int FROM_TICK = 8;
   public static final int GLOVES_FROM_TICK = 12;
   public static final int GLOVES_UNTIL_TICK = 87;
   public static final int GLOVES_COVER_FROM = 24;
   public static final int GLOVES_COVER_UNTIL = 77;
   public static final int BOOTS_FROM_TICK = 12;
   public static final int BOOTS_UNTIL_TICK = 84;
   public static final double HIP_Y = 12.0;
   public static final double RIGID_FROM = 14.5;
   public static final double CHEST_Y = 19.0;
   public static final double NECK_Y = 24.0;

   private CloverArmorFit() {
   }

   public static boolean fits(String bone) {
      return FIT.containsKey(bone) || bone.equals("bipedHead");
   }

   public static boolean fitsMask(String bone, int mask) {
      if (mask == 0) {
         return false;
      } else if ((mask & 1) == 0 || !FIT.containsKey(bone) && !bone.equals("bipedHead")) {
         return (mask & 2) == 0 || !bone.equals("bipedRightArm") && !bone.equals("bipedLeftArm") && !bone.equals("bipedBody")
            ? (mask & 4) != 0 && (bone.equals("bipedRightLeg") || bone.equals("bipedLeftLeg"))
            : true;
      } else {
         return true;
      }
   }

   static double ease(double d, double a, double b) {
      return d <= a ? d : a + (b - a) * (1.0 - Math.exp(-(d - a) / (b - a)));
   }

   public static double skinHeight(String bone, double y) {
      if (bone.equals("bipedBody") && !(y <= 12.0)) {
         return y >= 14.5 ? 19.0 : 12.0 + (y - 12.0) * 7.0 / 2.5;
      } else {
         return y;
      }
   }

   private static double[] tuckRegion(CloverArmorFit.Region r, double[] p) {
      double dx = p[0] - r.cx;
      double x = r.cx + Math.signum(dx) * ease(Math.abs(dx), r.ax, r.bx);
      double z = p[2] < 0.0 ? -ease(-p[2], r.af, r.bf) : ease(p[2], r.ab, r.bb);
      return new double[]{x, p[1], z};
   }

   public static double[] tuck(String bone, double[] p) {
      if (bone.equals("bipedHead")) {
         return new double[]{p[0], Math.max(p[1], 24.0), p[2]};
      } else {
         CloverArmorFit.Region r = FIT.get(bone);
         return r == null ? p : tuckRegion(r, p);
      }
   }

   public static double[] tuckMask(String bone, double[] p, int mask) {
      if (mask == 0) {
         return p;
      } else {
         boolean armor = (mask & 1) != 0;
         boolean arms = (mask & 2) != 0;
         boolean legs = (mask & 4) != 0;
         if (!arms || !bone.equals("bipedRightArm") && !bone.equals("bipedLeftArm")) {
            if (!legs || !bone.equals("bipedRightLeg") && !bone.equals("bipedLeftLeg")) {
               if (armor) {
                  return tuck(bone, p);
               } else if (arms && bone.equals("bipedBody") && p[1] >= 12.5) {
                  double x = Math.signum(p[0]) * ease(Math.abs(p[0]), 4.1, 4.35);
                  return new double[]{x, p[1], p[2]};
               } else {
                  return p;
               }
            } else {
               return tuckRegion(LIMB_FIT.get(bone), p);
            }
         } else {
            return tuckRegion(LIMB_FIT.get(bone), p);
         }
      }
   }

   private record Region(double cx, double ax, double af, double ab, double bx, double bf, double bb) {
   }
}
