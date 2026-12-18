package com.blockclover.combat.ai;

import java.util.UUID;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public interface FightBody {
   UUID id();

   Vec3 pos();

   Vec3 eye();

   Vec3 look();

   float yaw();

   AABB box();

   double health();

   double maxHealth();

   boolean alive();

   boolean onGround();

   boolean stunned();

   boolean bound();

   default String kit() {
      return "";
   }

   default boolean guarding() {
      return false;
   }

   default boolean warded() {
      return false;
   }

   default boolean meleeStance() {
      return false;
   }

   @Nullable
   FightBody.Cast cast();

   int swingTicks();

   public record Cast(String moveId, long open, long aim, long launch, long impact, long end) {
   }
}
