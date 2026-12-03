package net.arna.jcraft.common.effects;

import net.arna.jcraft.api.registry.JStatusRegistry;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;

public class KnockdownStatusEffect extends MobEffect {
   public KnockdownStatusEffect() {
      super(MobEffectCategory.NEUTRAL, 4473924);
      this.addAttributeModifier(Attributes.ARMOR, "BB2CA307-EEA6-B54C-B324-F7EB036289BF", 30.0, Operation.ADDITION)
         .addAttributeModifier(Attributes.ARMOR_TOUGHNESS, "3B9E3E15-2B1A-13F6-73D8-AB84287E7DF0", 20.0, Operation.ADDITION)
         .addAttributeModifier(Attributes.MOVEMENT_SPEED, "ADA0E470-7D4D-DF4E-DDB2-A1858C84236C", 0.0, Operation.MULTIPLY_TOTAL);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return duration <= 5;
   }

   public void addAttributeModifiers(LivingEntity entity, AttributeMap attributes, int amplifier) {
      super.addAttributeModifiers(entity, attributes, amplifier);
      if (entity.isPassenger()) {
         entity.stopRiding();
      }

      entity.setPose(entity instanceof Player ? Pose.SWIMMING : Pose.SLEEPING);
   }

   public void removeAttributeModifiers(LivingEntity entity, AttributeMap attributes, int amplifier) {
      super.removeAttributeModifiers(entity, attributes, amplifier);
      entity.setPose(Pose.STANDING);
   }

   public void applyEffectTick(LivingEntity entity, int amplifier) {
      entity.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
   }
}
