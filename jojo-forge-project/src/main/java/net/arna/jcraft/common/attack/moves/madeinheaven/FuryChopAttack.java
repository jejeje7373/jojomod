package net.arna.jcraft.common.attack.moves.madeinheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class FuryChopAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<FuryChopAttack<A>, A> {
   public FuryChopAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.hitSpark = JParticleType.HIT_SPARK_2;
   }

   @NonNull
   @Override
   public MoveType<FuryChopAttack<A>> getMoveType() {
      return FuryChopAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      user.addEffect(new MobEffectInstance(targets.isEmpty() ? MobEffects.DIG_SLOWDOWN : MobEffects.DIG_SPEED, 160, 0));
      return targets;
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 160, 0));
   }

   @NonNull
   protected FuryChopAttack<A> getThis() {
      return this;
   }

   @NonNull
   public FuryChopAttack<A> copy() {
      return this.copyExtras(
         new FuryChopAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<FuryChopAttack<?>> {
      public static final FuryChopAttack.Type INSTANCE = new FuryChopAttack.Type();

      @NonNull
      @Override
      protected App<Mu<FuryChopAttack<?>>, FuryChopAttack<?>> buildCodec(Instance<FuryChopAttack<?>> instance) {
         return this.attackDefault(instance, FuryChopAttack::new);
      }
   }
}
