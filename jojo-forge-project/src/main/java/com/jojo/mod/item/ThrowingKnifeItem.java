package com.jojo.mod.item;

import com.jojo.mod.entity.projectile.ThrownKnifeEntity;
import com.jojo.mod.stand.theworld.TheWorldBalance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public final class ThrowingKnifeItem extends Item {
   public ThrowingKnifeItem(Properties properties) {
      super(properties);
   }

   public int getUseDuration(ItemStack stack) {
      return 72000;
   }

   public UseAnim getUseAnimation(ItemStack stack) {
      return UseAnim.BOW;
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (player.getCooldowns().isOnCooldown(this)) {
         return InteractionResultHolder.fail(stack);
      } else {
         player.startUsingItem(hand);
         return InteractionResultHolder.consume(stack);
      }
   }

   public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeLeft) {
      if (living instanceof Player player) {
         int chargeTicks = Math.max(0, this.getUseDuration(stack) - timeLeft);
         if (chargeTicks > 0) {
            int balanceChargeTicks = TheWorldBalance.scaleThrowingKnifeItemCharge(chargeTicks);
            if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
               ThrownKnifeEntity knife = new ThrownKnifeEntity(serverLevel, player);
               knife.setCombatValues(TheWorldBalance.knifeDamage(balanceChargeTicks), 8, true);
               knife.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, TheWorldBalance.knifeSpeed(balanceChargeTicks), 0.15F);
               serverLevel.addFreshEntity(knife);
               serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.55F, 1.35F);
            }

            player.getCooldowns().addCooldown(this, 10);
            player.awardStat(Stats.ITEM_USED.get(this));
         }
      }
   }
}
