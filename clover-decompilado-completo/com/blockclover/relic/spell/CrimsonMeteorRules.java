package com.blockclover.relic.spell;

import net.minecraft.world.phys.Vec3;

public final class CrimsonMeteorRules {
   public static final String MOVE = "scroll_crimson_meteor";
   public static final double RANGE = 24.0;
   public static final double RADIUS = 4.0;
   public static final int IMPACT = 24;
   public static final int LOCK = 14;
   public static final float DAMAGE = 18.0F;
   public static final double DOWN = 1.5;
   public static final double UP = 3.0;
   public static final double CRATER_RADIUS = 4.0;
   public static final int CRATER_TICKS = 60;
   public static final int CRATER_EVERY = 20;
   public static final float CRATER_DAMAGE = 1.0F;
   public static final int CRATER_BURN = 2;
   public static final double CRATER_DOWN = 0.5;
   public static final double CRATER_UP = 1.0;
   public static final int END = 84;

   private CrimsonMeteorRules() {
   }

   public static boolean follows(int t) {
      return t < 14;
   }

   public static boolean crater(int t) {
      return t > 24 && t <= 84;
   }

   public static boolean inBlast(Vec3 centre, ScrollAreaRules.Body b) {
      return ScrollAreaRules.inCylinder(centre, 4.0, 1.5, 3.0, b);
   }

   public static boolean inCrater(Vec3 centre, ScrollAreaRules.Body b) {
      return ScrollAreaRules.inCylinder(centre, 4.0, 0.5, 1.0, b);
   }
}
