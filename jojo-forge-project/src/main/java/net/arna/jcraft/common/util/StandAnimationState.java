package net.arna.jcraft.common.util;

import net.arna.jcraft.api.attack.IAttacker;

public interface StandAnimationState<A extends IAttacker<A, ?>> {
   void playAnimation(A var1);

   default boolean mayLinger() {
      return false;
   }
}
