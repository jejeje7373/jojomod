package net.arna.jcraft.common.util;

import net.minecraft.world.entity.LivingEntity;

public interface IComboCounter {
   LivingEntity jcraft$getLastAttacked();

   void jcraft$setLastAttacked(LivingEntity var1);

   int jcraft$getComboCount();

   void jcraft$setComboCount(int var1);

   void jcraft$incrementComboCount();
}
