package net.arna.jcraft.common.attack.moves.theworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public final class TWDonutAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<TWDonutAttack<A>, A> {
   public TWDonutAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.hitSpark = JParticleType.HIT_SPARK_3;
   }

   @NonNull
   @Override
   public MoveType<TWDonutAttack<A>> getMoveType() {
      return TWDonutAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (targets.isEmpty()) {
         JCraft.stun(user, 30, 0);
      }

      return targets;
   }

   @Override
   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (attacker.hasUser() && !attacker.isRemote()) {
         attacker.getUserOrThrow().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 2, true, false));
      }
   }

   @NonNull
   protected TWDonutAttack<A> getThis() {
      return this;
   }

   @NonNull
   public TWDonutAttack<A> copy() {
      return this.copyExtras(
         new TWDonutAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<TWDonutAttack<?>> {
      public static final TWDonutAttack.Type INSTANCE = new TWDonutAttack.Type();

      @NonNull
      @Override
      protected App<Mu<TWDonutAttack<?>>, TWDonutAttack<?>> buildCodec(Instance<TWDonutAttack<?>> instance) {
         return this.attackDefault(instance, TWDonutAttack::new);
      }
   }
}
