package net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public final class ElbowAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<ElbowAttack<A>, A> {
   public ElbowAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.withLaunch();
      this.hitSpark = JParticleType.HIT_SPARK_2;
   }

   @NonNull
   @Override
   public MoveType<ElbowAttack<A>> getMoveType() {
      return ElbowAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);

      for (LivingEntity target : targets) {
         target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 5, 4, true, false));
      }

      return targets;
   }

   @NonNull
   protected ElbowAttack<A> getThis() {
      return this;
   }

   @NonNull
   public ElbowAttack<A> copy() {
      return this.copyExtras(
         new ElbowAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<ElbowAttack<?>> {
      public static final ElbowAttack.Type INSTANCE = new ElbowAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ElbowAttack<?>>, ElbowAttack<?>> buildCodec(Instance<ElbowAttack<?>> instance) {
         return this.attackDefault(instance, ElbowAttack::new);
      }
   }
}
