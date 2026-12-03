package net.arna.jcraft.common.item;

import java.util.List;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.projectile.BulletProjectile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class FVRevolverItem extends Item {
   public FVRevolverItem(Properties settings) {
      super(settings);
   }

   public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag context) {
      CompoundTag itemData = stack.getTag();
      if (itemData != null && itemData.contains("Shots")) {
         tooltip.add(Component.translatable("jcraft.revolver.shots").append(" §e" + itemData.get("Shots")));
      }

      super.appendHoverText(stack, world, tooltip, context);
   }

   public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
      ItemStack itemStack = user.getItemInHand(hand);
      if (!user.hasEffect((MobEffect)JStatusRegistry.DAZED.get()) && !user.isSpectator()) {
         CompoundTag data = itemStack.getOrCreateTag();
         int shots = data.getInt("Shots");
         if (shots < 1) {
            return InteractionResultHolder.fail(itemStack);
         } else {
            if (!world.isClientSide) {
               user.getCooldowns().addCooldown((Item)JItemRegistry.FV_REVOLVER.get(), 4);
               user.getCooldowns().addCooldown((Item)JItemRegistry.PEACEMAKER.get(), 4);
               fire(itemStack, world, user);
            }

            return InteractionResultHolder.success(itemStack);
         }
      } else {
         return InteractionResultHolder.fail(itemStack);
      }
   }

   public static void fire(ItemStack itemStack, Level world, LivingEntity user) {
      CompoundTag data = itemStack.getOrCreateTag();
      int shots = data.getInt("Shots");
      if (shots >= 1) {
         data.putInt("Shots", shots - 1);
         world.playSound(null, user.getX(), user.getY(), user.getZ(), (SoundEvent)JSoundRegistry.REVOLVER_FIRE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
         BulletProjectile bullet = new BulletProjectile(world, user, 9.0F, 10.0F, 2, 7.0F);
         bullet.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 10.0F, 0.0F);
         world.addFreshEntity(bullet);
         if (user instanceof Player player) {
            player.getCooldowns().addCooldown((Item)JItemRegistry.FV_REVOLVER.get(), 11);
            player.getCooldowns().addCooldown((Item)JItemRegistry.PEACEMAKER.get(), 11);
            player.awardStat(Stats.ITEM_USED.get((Item)JItemRegistry.FV_REVOLVER.get()));
         }
      }
   }

   public void inventoryTick(ItemStack stack, Level world, Entity entity, int slot, boolean selected) {
      if (!world.isClientSide()) {
         stack.setDamageValue(stack.getDamageValue() + 1);
         if (stack.getMaxDamage() - stack.getDamageValue() <= 0) {
            stack.shrink(1);
         }
      }

      super.inventoryTick(stack, world, entity, slot, selected);
   }

   public ItemStack getDefaultInstance() {
      ItemStack s = new ItemStack(this);
      CompoundTag nbt = s.getOrCreateTag();
      nbt.putInt("Shots", 6);
      return s;
   }
}
