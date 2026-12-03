package com.jojo.mod.mob;

import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

public class SbrRegistrarEntity extends PathfinderMob implements Merchant {
   @Nullable
   private Player tradingPlayer;
   @Nullable
   private MerchantOffers offers;

   public SbrRegistrarEntity(EntityType<? extends PathfinderMob> var1, Level var2) {
      super(var1, var2);
      this.setPersistenceRequired();
      if (!var2.isClientSide() && !this.hasCustomName()) {
         this.setCustomName(Component.literal("Inscripcion SBR (32 Esmeraldas)"));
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
         if (var2 == InteractionHand.MAIN_HAND && this.tradingPlayer == null) {
            this.setTradingPlayer(var1);
            this.openTradingScreen(var1, Component.literal("Inscripcion Steel Ball Run"), 1);
         }

         return InteractionResult.CONSUME;
      }
   }

   public void setTradingPlayer(@Nullable Player var1) {
      this.tradingPlayer = var1;
   }

   @Nullable
   public Player getTradingPlayer() {
      return this.tradingPlayer;
   }

   public MerchantOffers getOffers() {
      if (this.offers == null) {
         this.offers = new MerchantOffers();
         this.offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 32), SbrRaceManager.createSbrTicket(), 999, 5, 0.0F));
      }

      return this.offers;
   }

   public void overrideOffers(MerchantOffers var1) {
      this.offers = var1;
   }

   public void notifyTrade(MerchantOffer var1) {
      var1.increaseUses();
      if (this.tradingPlayer instanceof ServerPlayer var2) {
         SbrRaceManager.onTicketPurchased(var2);
      }
   }

   public void notifyTradeUpdated(ItemStack var1) {
   }

   public int getVillagerXp() {
      return 0;
   }

   public void overrideXp(int var1) {
   }

   public boolean showProgressBar() {
      return false;
   }

   public SoundEvent getNotifyTradeSound() {
      return SoundEvents.TRIDENT_RETURN;
   }

   public boolean isClientSide() {
      return this.level().isClientSide();
   }

   public boolean removeWhenFarAway(double var1) {
      return false;
   }
}
