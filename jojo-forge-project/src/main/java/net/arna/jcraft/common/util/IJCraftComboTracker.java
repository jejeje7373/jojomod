package net.arna.jcraft.common.util;

import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.world.entity.LivingEntity;

public interface IJCraftComboTracker {
   float jcraft$getDamageScaling();

   int jcraft$getHitCount();

   boolean jcraft$addMoveToCombo(LivingEntity var1, MoveUsage var2);

   boolean jcraft$comboFromAttackerContains(LivingEntity var1, AbstractMove<?, ?> var2);

   void jcraft$increaseHitCount(boolean var1);

   void jcraft$resetCombo();
}
