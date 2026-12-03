package net.arna.jcraft.common.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.ImmutableMultimap.Builder;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public class KnifeBundleItem extends KnifeItem {
   private final Multimap<Attribute, AttributeModifier> attributeModifiers;

   public KnifeBundleItem(Properties settings) {
      super(settings);
      Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
      builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", 6.0, Operation.ADDITION));
      builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier", -2.8, Operation.ADDITION));
      this.attributeModifiers = builder.build();
   }

   @Override
   protected float getChargeTime() {
      return 20.0F;
   }

   @Override
   public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
      if (!user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         if (!world.isClientSide) {
            float speedMult = this.getSpeedMult(stack, remainingUseTicks);
            if (user instanceof ServerPlayer serverPlayer) {
               serverPlayer.getCooldowns().addCooldown(this, 60);
               serverPlayer.awardStat(Stats.ITEM_USED.get(this));
               if (!serverPlayer.getAbilities().instabuild) {
                  stack.shrink(1);
               }
            }

            RandomSource random = RandomSource.create();

            for (int i = 0; i < 9; i++) {
               KnifeProjectile knife = new KnifeProjectile(world, user);
               knife.setPos(knife.position().add(random.triangle(0.0, 0.5), random.triangle(0.0, 0.5), random.triangle(0.0, 0.5)));
               knife.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 1.5F * speedMult, 5.0F);
               world.addFreshEntity(knife);
            }
         } else {
            world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL, 0.5F, 1.0F);
         }
      }
   }

   @Override
   public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
      return slot == EquipmentSlot.MAINHAND ? this.attributeModifiers : super.getDefaultAttributeModifiers(slot);
   }
}
