package net.arna.jcraft.common.effects;

import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class BleedingEffect extends MobEffect {
   public BleedingEffect() {
      super(MobEffectCategory.HARMFUL, 7280150);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      int i = 40 >> amplifier;
      return i > 0 ? duration % i == 0 : true;
   }

   public void applyEffectTick(LivingEntity entity, int amplifier) {
      DamageSource source = JDamageSources.bleeding(entity.level());
      if (!((float)entity.invulnerableTime > 10.0F)) {
         Attacks.damageLogic(
            entity.level(),
            entity,
            new AttackData(Vec3.ZERO, 0, 0, false, 1.0F, false, 0, source, null, CommonHitPropertyComponent.HitAnimation.MID, null, false, false, false)
         );
      }
   }
}
