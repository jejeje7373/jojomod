package net.arna.jcraft.common.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.ImmutableMultimap.Builder;
import java.util.List;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class KnifeItem extends Item {
   private final Multimap<Attribute, AttributeModifier> attributeModifiers;

   public KnifeItem(Properties settings) {
      super(settings);
      Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
      builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", 4.0, Operation.ADDITION));
      builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier", -2.2, Operation.ADDITION));
      this.attributeModifiers = builder.build();
   }

   public int getUseDuration(@NotNull ItemStack stack) {
      return 7200;
   }

   public UseAnim getUseAnimation(ItemStack stack) {
      return UseAnim.SPEAR;
   }

   public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
      ItemStack stack = user.getItemInHand(hand);
      if (user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         return InteractionResultHolder.fail(stack);
      } else {
         user.startUsingItem(hand);
         return InteractionResultHolder.consume(stack);
      }
   }

   protected float getSpeedMult(ItemStack stack, int remainingUseTicks) {
      float speedMult = (float)(this.getUseDuration(stack) - remainingUseTicks);
      if (speedMult > this.getChargeTime()) {
         speedMult = this.getChargeTime();
      }

      return speedMult / this.getChargeTime();
   }

   protected float getChargeTime() {
      return 10.0F;
   }

   public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag context) {
      tooltip.add(Component.translatable("jcraft.knife.chargetime").append(" §e" + this.getChargeTime() / 20.0F + "§9s"));
      super.appendHoverText(stack, world, tooltip, context);
   }

   public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
      if (!user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         if (!world.isClientSide) {
            if (user instanceof ServerPlayer serverPlayer) {
               serverPlayer.getCooldowns().addCooldown(this, 15);
               serverPlayer.awardStat(Stats.ITEM_USED.get(this));
               if (!serverPlayer.getAbilities().instabuild) {
                  stack.shrink(1);
               }
            }

            KnifeProjectile knife = new KnifeProjectile(world, user);
            knife.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 1.5F * this.getSpeedMult(stack, remainingUseTicks), 0.0F);
            world.addFreshEntity(knife);
         } else {
            world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL, 0.5F, 1.0F);
         }
      }
   }

   public boolean canAttackBlock(BlockState state, Level world, BlockPos pos, Player miner) {
      return !miner.isCreative();
   }

   public boolean isCorrectToolForDrops(BlockState state) {
      return state.is(Blocks.COBWEB);
   }

   public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
      return slot == EquipmentSlot.MAINHAND ? this.attributeModifiers : super.getDefaultAttributeModifiers(slot);
   }
}
