package net.arna.jcraft.common.item;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.projectile.GasCanProjectile;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public class GasCanItem extends Item {
   public static final int COOLDOWN_DURATION = 100;

   public GasCanItem(Properties properties) {
      super(properties);
   }

   public int getUseDuration(@NotNull ItemStack stack) {
      return 7200;
   }

   @NotNull
   public UseAnim getUseAnimation(@NotNull ItemStack stack) {
      return UseAnim.SPEAR;
   }

   @NotNull
   public InteractionResultHolder<ItemStack> use(@NonNull Level level, @NonNull Player player, @NonNull InteractionHand usedHand) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else if (usedHand == null) {
         throw new NullPointerException("usedHand is marked non-null but is null");
      } else {
         ItemStack stack = player.getItemInHand(usedHand);
         if (player.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
            return InteractionResultHolder.fail(stack);
         } else {
            player.startUsingItem(usedHand);
            return InteractionResultHolder.consume(stack);
         }
      }
   }

   public void releaseUsing(@NotNull ItemStack stack, @NotNull Level level, @NotNull LivingEntity user, int timeCharged) {
      if (!user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         if (user.getItemInHand(user.getUsedItemHand()) == stack) {
            level.playSound(
               null,
               user.getX(),
               user.getY(),
               user.getZ(),
               (SoundEvent)JSoundRegistry.GAS_CAN_TOSS.get(),
               SoundSource.NEUTRAL,
               0.5F,
               0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F)
            );
            if (!level.isClientSide()) {
               GasCanProjectile projectile = new GasCanProjectile(user, level);
               projectile.setItem(stack);
               projectile.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, this.getSpeedMult(stack, timeCharged), 1.0F);
               level.addFreshEntity(projectile);
            }

            if (user instanceof Player player) {
               player.getCooldowns().addCooldown(this, 100);
               player.awardStat(Stats.ITEM_USED.get(this));
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }
            }
         }
      }
   }

   private float getSpeedMult(ItemStack stack, int remainingUseTicks) {
      float speedMult = (float)(this.getUseDuration(stack) - remainingUseTicks);
      if (speedMult > this.getChargeTime()) {
         speedMult = this.getChargeTime();
      }

      return speedMult / this.getChargeTime();
   }

   private float getChargeTime() {
      return 20.0F;
   }
}
