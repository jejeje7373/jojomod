package com.jojo.mod.stand.entity;

import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.mining.StandBarrageMiningProfile;
import com.jojo.mod.stand.theworld.TheWorldBalance;
import com.jojo.mod.stand.theworld.TheWorldCombatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

public final class TheWorldStandEntity extends AbstractStandEntity {
   public TheWorldStandEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
      super(entityType, level);
   }

   @Override
   public StandBarrageMiningProfile getBarrageMiningProfile() {
      return StandBarrageMiningProfile.NETHERITE;
   }

   @Override
   public void tick() {
      super.tick();
      if (!this.level().isClientSide()) {
         StandActionState state = this.getActionState();
         if (state.isComboAttack()) {
            int combo = switch (state) {
               case ATTACK_2 -> 2;
               case ATTACK_3 -> 3;
               case ATTACK_4 -> 4;
               case ATTACK_5 -> 5;
               default -> 1;
            };
            if (this.getActionTick() == TheWorldBalance.basicHitTick(combo)) {
               if (this.getOwnerPlayer() instanceof ServerPlayer owner) {
                  TheWorldCombatHandler.executeBasicAttack(owner, combo);
               }
            }
         }
      }
   }
}
