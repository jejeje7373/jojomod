package com.jojo.mod.dialogue;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * Server-backed Merchant adapter opened from RPG dialogue options to show a native Minecraft trade screen
 * while keeping NPC reputation synced on completed trades.
 */
public final class DialogueMerchantSession implements Merchant {
   private final AbstractSmartNpcEntity npc;
   private MerchantOffers offers;
   @Nullable
   private Player tradingPlayer;

   public DialogueMerchantSession(AbstractSmartNpcEntity npc, @Nullable MerchantOffers offers) {
      this.npc = npc;
      this.offers = offers == null ? new MerchantOffers() : offers;
   }

   public void openFor(ServerPlayer player, String title) {
      if (player == null || !this.npc.isAlive() || this.npc.isRemoved()) {
         return;
      }
      this.setTradingPlayer(player);
      this.openTradingScreen(player, Component.literal(title == null || title.isEmpty() ? this.npc.getNpcSpeakerName() : title), 1);
   }

   @Override
   public void setTradingPlayer(@Nullable Player player) {
      this.tradingPlayer = player;
   }

   @Nullable
   @Override
   public Player getTradingPlayer() {
      return this.tradingPlayer;
   }

   @Override
   public MerchantOffers getOffers() {
      return this.offers;
   }

   @Override
   public void overrideOffers(MerchantOffers offers) {
      this.offers = offers == null ? new MerchantOffers() : offers;
   }

   @Override
   public void notifyTrade(MerchantOffer offer) {
      offer.increaseUses();
      if (this.tradingPlayer instanceof ServerPlayer sp && this.npc.isAlive()) {
         this.npc.modifyReputation(sp.getUUID(), 2);
         if (this.npc.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.npc.getX(), this.npc.getY() + 1.8, this.npc.getZ(), 4, 0.3, 0.3, 0.3, 0.02);
         }
      }
   }

   @Override
   public void notifyTradeUpdated(ItemStack stack) {
   }

   @Override
   public int getVillagerXp() {
      return 0;
   }

   @Override
   public void overrideXp(int xp) {
   }

   @Override
   public boolean showProgressBar() {
      return false;
   }

   @Override
   public SoundEvent getNotifyTradeSound() {
      return SoundEvents.VILLAGER_YES;
   }

   @Override
   public boolean isClientSide() {
      return this.npc.level().isClientSide();
   }
}
