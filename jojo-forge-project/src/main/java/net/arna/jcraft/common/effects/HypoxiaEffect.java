package net.arna.jcraft.common.effects;

import java.util.HashMap;
import java.util.UUID;
import java.util.Map.Entry;
import lombok.NonNull;
import net.minecraft.util.Tuple;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

public class HypoxiaEffect extends MobEffect {
   private final HashMap<Integer, Tuple<Attribute, AttributeModifier>> attributeModifiersBySeverity = new HashMap<>();

   public HypoxiaEffect() {
      super(MobEffectCategory.HARMFUL, 8752176);
      this.attributeModifiersBySeverity
         .put(0, new Tuple(Attributes.ATTACK_DAMAGE, new AttributeModifier(UUID.randomUUID(), this::getDescriptionId, -0.2, Operation.MULTIPLY_BASE)));
      this.attributeModifiersBySeverity
         .put(1, new Tuple(Attributes.MOVEMENT_SPEED, new AttributeModifier(UUID.randomUUID(), this::getDescriptionId, -0.2, Operation.MULTIPLY_BASE)));
      this.attributeModifiersBySeverity
         .put(2, new Tuple(Attributes.ATTACK_SPEED, new AttributeModifier(UUID.randomUUID(), this::getDescriptionId, -0.2, Operation.MULTIPLY_BASE)));
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return duration % 20 == 0;
   }

   public void applyEffectTick(@NonNull LivingEntity livingEntity, int amplifier) {
      if (livingEntity == null) {
         throw new NullPointerException("livingEntity is marked non-null but is null");
      } else {
         super.applyEffectTick(livingEntity, amplifier);
         if (amplifier >= 2) {
            int airSupply = livingEntity.getAirSupply();
            if (airSupply <= 0) {
               livingEntity.hurt(livingEntity.damageSources().drown(), 2.0F);
            }

            livingEntity.setAirSupply(airSupply - 20);
         }
      }
   }

   public void addAttributeModifiers(@NonNull LivingEntity livingEntity, @NonNull AttributeMap attributeMap, int amplifier) {
      if (livingEntity == null) {
         throw new NullPointerException("livingEntity is marked non-null but is null");
      } else if (attributeMap == null) {
         throw new NullPointerException("attributeMap is marked non-null but is null");
      } else {
         for (Entry<Integer, Tuple<Attribute, AttributeModifier>> entry : this.attributeModifiersBySeverity.entrySet()) {
            if (amplifier >= entry.getKey()) {
               Tuple<Attribute, AttributeModifier> modifier = entry.getValue();
               Attribute attribute = (Attribute)modifier.getA();
               AttributeInstance attributeInstance = attributeMap.getInstance(attribute);
               if (attributeInstance != null) {
                  int multiplier = amplifier;
                  if (attribute == Attributes.MOVEMENT_SPEED && amplifier > 2) {
                     multiplier = 2;
                  }

                  AttributeModifier attributeModifier = (AttributeModifier)modifier.getB();
                  attributeInstance.removeModifier(attributeModifier);
                  attributeInstance.addPermanentModifier(
                     new AttributeModifier(
                        attributeModifier.getId(),
                        this.getDescriptionId() + " " + multiplier,
                        this.getAttributeModifierValue(multiplier, attributeModifier),
                        attributeModifier.getOperation()
                     )
                  );
               }
            }
         }
      }
   }

   public void removeAttributeModifiers(@NonNull LivingEntity livingEntity, @NonNull AttributeMap attributeMap, int amplifier) {
      if (livingEntity == null) {
         throw new NullPointerException("livingEntity is marked non-null but is null");
      } else if (attributeMap == null) {
         throw new NullPointerException("attributeMap is marked non-null but is null");
      } else {
         for (Entry<Integer, Tuple<Attribute, AttributeModifier>> entry : this.attributeModifiersBySeverity.entrySet()) {
            Tuple<Attribute, AttributeModifier> modifier = entry.getValue();
            AttributeInstance attributeInstance = attributeMap.getInstance((Attribute)modifier.getA());
            if (attributeInstance != null) {
               attributeInstance.removeModifier((AttributeModifier)modifier.getB());
            }
         }
      }
   }
}
