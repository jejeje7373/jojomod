package com.jojo.mod.mob;

import com.jojo.mod.quest.NpcDialogueServerHandler;
import com.jojo.mod.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;

public class GyroZeppeliEntity extends PathfinderMob {
   public GyroZeppeliEntity(EntityType var1, Level var2) {
      super(var1, var2);
      this.setPersistenceRequired();
      if (!var2.isClientSide()) {
         if (!this.hasCustomName()) {
            this.setCustomName(Component.literal("Gyro Zeppeli"));
            this.setCustomNameVisible(true);
         }

         this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack((ItemLike)ModItems.STEEL_BALL.get()));
         this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
      }
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 10.0F));
      this.goalSelector.addGoal(2, new RandomLookAroundGoal(this));
   }

   public boolean removeWhenFarAway(double var1) {
      return false;
   }

   public boolean hurt(DamageSource var1, float var2) {
      Entity var3 = var1.getEntity();
      return var3 instanceof Player && !((Player)var3).isCreative() ? false : super.hurt(var1, var2);
   }

   protected InteractionResult mobInteract(Player var1, InteractionHand var2) {
      if (var2 != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else {
         if (!this.level().isClientSide() && var1 instanceof ServerPlayer) {
            NpcDialogueServerHandler.openGyroDialogue((ServerPlayer)var1, this);
         }

         return InteractionResult.sidedSuccess(this.level().isClientSide());
      }
   }
}
