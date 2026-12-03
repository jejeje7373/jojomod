package net.arna.jcraft.common.attack.moves.cream;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class DestroyAttack<A extends StandEntity<? extends A, ?>> extends AbstractSimpleAttack<DestroyAttack<A>, A> {
   private final int knockdownDuration;

   public DestroyAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      int knockdownDuration
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.knockdownDuration = knockdownDuration;
      this.hitSpark = JParticleType.HIT_SPARK_3;
   }

   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      Attacks.trueDamage(8.0F, JDamageSources.stand(attacker), target);
      target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), this.knockdownDuration, 0, true, false));
   }

   @NotNull
   @Override
   public MoveType<DestroyAttack<A>> getMoveType() {
      return DestroyAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected DestroyAttack<A> getThis() {
      return this;
   }

   @NonNull
   public DestroyAttack<A> copy() {
      return this.copyExtras(
         new DestroyAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.knockdownDuration
         )
      );
   }

   public int getKnockdownDuration() {
      return this.knockdownDuration;
   }

   public static class Type extends AbstractSimpleAttack.Type<DestroyAttack<?>> {
      public static final DestroyAttack.Type INSTANCE = new DestroyAttack.Type();

      @NotNull
      @Override
      protected App<Mu<DestroyAttack<?>>, DestroyAttack<?>> buildCodec(Instance<DestroyAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("knockdown_duration").forGetter(DestroyAttack::getKnockdownDuration)
            )
            .apply(instance, this.applyAttackExtras(DestroyAttack::new));
      }
   }
}
