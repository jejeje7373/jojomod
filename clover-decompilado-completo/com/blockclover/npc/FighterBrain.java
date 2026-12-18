package com.blockclover.npc;

import com.blockclover.scaling.GroupScaling;
import net.minecraft.world.damagesource.DamageSource;
import org.jspecify.annotations.Nullable;

public interface FighterBrain {
   @Nullable
   default GroupScaling.Encounter scaling() {
      return null;
   }

   void tick();

   boolean onHurt(DamageSource var1, float var2);

   void stop();
}
