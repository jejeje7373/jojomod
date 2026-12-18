package com.blockclover.combat.ai;

import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record Snapshot(
   long tick,
   Vec3 pos,
   Vec3 velocity,
   Vec3 look,
   String castMove,
   Snapshot.Cast cast,
   boolean swung,
   double health,
   boolean held,
   boolean airborne,
   boolean melee
) {
   public Snapshot(
      long tick, Vec3 pos, Vec3 velocity, Vec3 look, String castMove, Snapshot.Cast cast, boolean swung, double health, boolean held, boolean airborne
   ) {
      this(tick, pos, velocity, look, castMove, cast, swung, health, held, airborne, false);
   }

   public static enum Cast {
      NONE,
      SUMMON,
      OPEN,
      AIMING,
      FLYING,
      RECOVERY;

      static Snapshot.Cast at(long now, @Nullable FightBody.Cast c) {
         return c == null ? NONE : (now < c.open() ? SUMMON : (now < c.aim() ? OPEN : (now < c.launch() ? AIMING : (now <= c.impact() ? FLYING : RECOVERY))));
      }
   }
}
