package com.blockclover.encounter;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class ArenaRules {
   public static final int ENTER = 24;
   public static final int EXIT = 28;
   public static final int APPROACH = 48;
   public static final int HEIGHT = 16;

   private ArenaRules() {
   }

   public static boolean inside(double dx, double dy, double dz, boolean admitted) {
      int radius = admitted ? 28 : 24;
      return Math.abs(dy) <= 16 + (admitted ? 4 : 0) && dx * dx + dz * dz <= radius * radius;
   }

   static boolean inside(double dx, double dy, double dz, boolean admitted, boolean airborne) {
      return inside(dx, dy, dz, admitted) || admitted && airborne && dy > 16.0 && dx * dx + dz * dz <= 784.0;
   }

   public static boolean withinFight(ServerPlayer player, Vec3 point) {
      Vec3 c = FightArenas.admittedCenter(player);
      return c == null || inside(point.x - c.x, point.y - c.y, point.z - c.z, true);
   }
}
