package com.blockclover.combat.ai;

import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public interface FightArena {
   long now();

   List<FightBody> near(Vec3 var1, double var2);

   @Nullable
   FightBody find(UUID var1);

   boolean canHarm(FightBody var1, FightBody var2);

   @Nullable
   default UUID threatTarget(FightBody fighter) {
      return null;
   }

   @Nullable
   default FightBody ward(FightBody fighter) {
      return null;
   }

   boolean sees(FightBody var1, FightBody var2);

   boolean safe(FightBody var1, Vec3 var2);

   boolean hazard(FightBody var1, Vec3 var2);

   boolean wall(FightBody var1, Vec3 var2, Vec3 var3);

   default double difficultyScale() {
      return 1.0;
   }

   RandomGenerator random();

   FightMemory memory();
}
