package com.blockclover.relic.spell;

import net.minecraft.world.phys.Vec3;

public final class DesertCoffinRules {
   public static final String MOVE = "scroll_desert_coffin";
   public static final double RANGE = 16.0;
   public static final double RADIUS = 3.0;
   public static final int CLOSE = 16;
   public static final int ROOT_TICKS = 30;
   public static final float DAMAGE = 8.0F;
   public static final double DOWN = 1.0;
   public static final double UP = 1.0;

   private DesertCoffinRules() {
   }

   public static boolean closes(int t) {
      return t == 16;
   }

   public static boolean caught(Vec3 centre, ScrollAreaRules.Body b) {
      double feet = b.y() - centre.y;
      return feet >= -1.000000001 && feet <= 1.000000001 && ScrollAreaRules.inCylinder(centre, 3.0, 1.0, 1.0, b);
   }

   public static int rootTicks(boolean boss, boolean armoured, boolean alreadyBound, boolean bindImmune) {
      return !boss && !armoured && !alreadyBound && !bindImmune ? 30 : 0;
   }

   public static boolean canRoot(boolean boss, boolean armoured, boolean alreadyBound, boolean bindImmune) {
      return rootTicks(boss, armoured, alreadyBound, bindImmune) > 0;
   }
}
