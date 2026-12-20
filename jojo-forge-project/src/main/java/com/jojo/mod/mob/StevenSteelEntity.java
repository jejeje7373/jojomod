package com.jojo.mod.mob;

import com.jojo.mod.worldgen.SbrVillageRuntimeUpgrader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class StevenSteelEntity extends PathfinderMob {
   public StevenSteelEntity(EntityType<? extends PathfinderMob> var1, Level var2) {
      super(var1, var2);
      this.setPersistenceRequired();
      if (!var2.isClientSide() && !this.hasCustomName()) {
         this.setCustomName(Component.literal("Steven Steel"));
         this.setCustomNameVisible(true);
      }
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 12.0F));
      this.goalSelector.addGoal(2, new RandomLookAroundGoal(this));
   }

   public boolean removeWhenFarAway(double var1) {
      return false;
   }

   public boolean hurt(DamageSource var1, float var2) {
      if (var1.getEntity() instanceof Player var3 && var3.isCreative()) {
         return super.hurt(var1, var2);
      }

      return false;
   }

   protected InteractionResult mobInteract(Player var1, InteractionHand var2) {
      if (var2 != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else {
         if (!this.level().isClientSide() && var1 instanceof ServerPlayer var3) {
            SbrRaceManager.handleStevenSteelInteract(var3, this);
         }

         return InteractionResult.sidedSuccess(this.level().isClientSide());
      }
   }

   protected void customServerAiStep() {
      super.customServerAiStep();
      FukoSupport.ensureFukoNearStevenSteel(this);
      if (this.tickCount % 100 == 10 && this.level() instanceof ServerLevel serverLevel) {
         SbrVillageRuntimeUpgrader.ensureStartVillageUpgraded(serverLevel, this.blockPosition());
      }
   }
}
