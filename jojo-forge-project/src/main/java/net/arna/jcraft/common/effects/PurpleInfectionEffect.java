package net.arna.jcraft.common.effects;

import java.util.WeakHashMap;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class PurpleInfectionEffect extends MobEffect {
   private static final WeakHashMap<LivingEntity, LivingEntity> INFECTORS = new WeakHashMap<>();

   public static void trackInfector(LivingEntity victim, @Nullable LivingEntity infector) {
      if (infector != null) {
         INFECTORS.put(victim, infector);
      }
   }

   public PurpleInfectionEffect() {
      super(MobEffectCategory.HARMFUL, 10701493);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      int i = 40 >> amplifier;
      return i > 0 ? duration % i == 0 : true;
   }

   public void applyEffectTick(LivingEntity entity, int amplifier) {
      StandType standType = JComponentPlatformUtils.getStandComponent(entity).getType();
      float damage = 0.6666F;
      if (standType == JStandTypeRegistry.PURPLE_HAZE_DISTORTION.get()) {
         damage /= 3.0F;
      }

      LivingEntity infector = INFECTORS.get(entity);
      DamageSource source = JDamageSources.phpoison(entity.level(), infector);
      if (!((float)entity.invulnerableTime > 10.0F)) {
         Attacks.damageLogic(
            entity.level(),
            entity,
            new AttackData(
               Vec3.ZERO, 0, 0, false, damage, false, 0, source, infector, CommonHitPropertyComponent.HitAnimation.MID, null, false, false, false
            )
         );
      }
   }
}
