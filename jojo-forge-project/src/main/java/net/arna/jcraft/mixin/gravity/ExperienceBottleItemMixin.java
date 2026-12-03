package net.arna.jcraft.mixin.gravity;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownExperienceBottle;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({ExperienceBottleItem.class})
public abstract class ExperienceBottleItemMixin extends Item {
   public ExperienceBottleItemMixin(Properties settings) {
      super(settings);
   }

   public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
      ItemStack itemStack = user.getItemInHand(hand);
      world.playSound(
         null,
         user.getX(),
         user.getY(),
         user.getZ(),
         SoundEvents.EXPERIENCE_BOTTLE_THROW,
         SoundSource.NEUTRAL,
         0.5F,
         0.4F / (world.getRandom().nextFloat() * 0.4F + 0.8F)
      );
      if (!world.isClientSide) {
         ThrownExperienceBottle experienceBottleEntity = new ThrownExperienceBottle(world, user);
         experienceBottleEntity.setItem(itemStack);
         experienceBottleEntity.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 0.7F, 1.0F);
         world.addFreshEntity(experienceBottleEntity);
      }

      user.awardStat(Stats.ITEM_USED.get(this));
      if (!user.getAbilities().instabuild) {
         itemStack.shrink(1);
      }

      return InteractionResultHolder.sidedSuccess(itemStack, world.isClientSide());
   }
}
