package com.blockclover.magic;

import net.minecraft.world.phys.Vec3;

public final class RevchiChainLead {
   private RevchiChainLead() {
   }

   public static Vec3 lead(Vec3 feet, Vec3 perTick, int ticks, double max, Vec3 caster, double stopGap) {
      double dx = perTick.x * ticks;
      double dz = perTick.z * ticks;
      double shift = Math.hypot(dx, dz);
      double toX = caster.x - feet.x;
      double toZ = caster.z - feet.z;
      double cap = dx * toX + dz * toZ > 0.0 ? Math.min(max, Math.max(0.0, Math.hypot(toX, toZ) - stopGap)) : max;
      if (shift > cap && shift > 1.0E-9) {
         dx *= cap / shift;
         dz *= cap / shift;
      }

      return new Vec3(feet.x + dx, feet.y, feet.z + dz);
   }
}
