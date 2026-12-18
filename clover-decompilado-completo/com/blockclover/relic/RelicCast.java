package com.blockclover.relic;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record RelicCast(LivingEntity caster, String moveId, Slot slot, long start, @Nullable Vec3 aimAtLock, boolean npc) {
   public long startTick() {
      return this.start;
   }

   public RelicCast withAim(Vec3 aim) {
      return new RelicCast(this.caster, this.moveId, this.slot, this.start, aim, this.npc);
   }
}
