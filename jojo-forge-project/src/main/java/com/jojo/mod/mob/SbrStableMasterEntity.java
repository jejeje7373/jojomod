package com.jojo.mod.mob;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class SbrStableMasterEntity extends PathfinderMob {
   public SbrStableMasterEntity(EntityType<? extends PathfinderMob> var1, Level var2) {
      super(var1, var2);
      this.setPersistenceRequired();
      if (!var2.isClientSide() && !this.hasCustomName()) {
         this.setCustomName(Component.literal("Encargado del Establo SBR"));
         this.setCustomNameVisible(true);
      }
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0F));
   }

   protected InteractionResult mobInteract(Player var1, InteractionHand var2) {
      if (this.level().isClientSide()) {
         return InteractionResult.SUCCESS;
      } else {
         if (var2 == InteractionHand.MAIN_HAND && var1 instanceof ServerPlayer var3) {
            SbrRaceManager.handleStableMasterInteract(var3, this);
         }

         return InteractionResult.CONSUME;
      }
   }

   public boolean removeWhenFarAway(double var1) {
      return false;
   }
}
