package com.jojo.mod.item;

import com.jojo.mod.mob.YefriEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public class BeerItem extends Item {
   public BeerItem(Properties var1) {
      super(var1);
   }

   public UseAnim getUseAnimation(ItemStack var1) {
      return UseAnim.DRINK;
   }

   public int getUseDuration(ItemStack var1) {
      return 32;
   }

   public InteractionResultHolder<ItemStack> use(Level var1, Player var2, InteractionHand var3) {
      return ItemUtils.startUsingInstantly(var1, var2, var3);
   }

   public ItemStack finishUsingItem(ItemStack var1, Level var2, LivingEntity var3) {
      if (!var2.isClientSide()) {
         var2.playSound(null, var3.getX(), var3.getY(), var3.getZ(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.8F, 1.0F);
         var3.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0));
         var3.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 0));
         if (!(var3 instanceof Player var4) || !var4.getAbilities().instabuild) {
            var1.shrink(1);
         }
      }

      return var1;
   }

   public InteractionResult interactLivingEntity(ItemStack var1, Player var2, LivingEntity var3, InteractionHand var4) {
      if (var3 instanceof YefriEntity var5) {
         if (!var2.level().isClientSide()) {
            var5.onGivenBeer(var2, var1);
         }

         return InteractionResult.sidedSuccess(var2.level().isClientSide());
      } else {
         return super.interactLivingEntity(var1, var2, var3, var4);
      }
   }
}
