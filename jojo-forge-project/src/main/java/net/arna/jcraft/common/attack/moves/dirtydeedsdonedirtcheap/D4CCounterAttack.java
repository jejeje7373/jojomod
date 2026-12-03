package net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.attack.moves.shared.CounterMissMove;
import net.arna.jcraft.common.entity.stand.D4CEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class D4CCounterAttack extends AbstractCounterAttack<D4CCounterAttack, D4CEntity> {
   private final CounterMissMove<D4CEntity> counterMiss = new CounterMissMove<>(10);

   public D4CCounterAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<D4CCounterAttack> getMoveType() {
      return D4CCounterAttack.Type.INSTANCE;
   }

   public void whiff(@NonNull D4CEntity attacker, @NonNull LivingEntity user) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         attacker.setMove(this.counterMiss, D4CEntity.State.COUNTER_MISS);
         JCraft.stun(user, this.counterMiss.getDuration(), 0);
      }
   }

   public void counter(@NonNull D4CEntity attacker, Entity countered, DamageSource counteredDamageSource) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else {
         super.counter(attacker, countered, counteredDamageSource);
         boolean bl = counteredDamageSource.is(DamageTypes.MOB_PROJECTILE);
         boolean bl2 = counteredDamageSource.is(DamageTypes.MAGIC);
         if (countered != null && attacker.hasUser() && !bl && !bl2) {
            LivingEntity user = attacker.getUserOrThrow();
            Vec3 trueKnockback = countered.position().subtract(user.position()).normalize().scale(1.5);
            countered.push(trueKnockback.x, 0.5, trueKnockback.z);
            countered.hurtMarked = true;
            if (countered instanceof LivingEntity livingEntity) {
               livingEntity.hurt(livingEntity.level().damageSources().mobAttack(user), 10.0F);
               JCraft.stun(livingEntity, 20, 3);
               JUtils.cancelMoves(livingEntity);
            }

            attacker.level()
               .playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0F, 1.0F);
            attacker.playSound((SoundEvent)JSoundRegistry.D4C_COUNTER.get(), 1.0F, 1.0F);
         }
      }
   }

   @NonNull
   protected D4CCounterAttack getThis() {
      return this;
   }

   @NonNull
   public D4CCounterAttack copy() {
      return this.copyExtras(new D4CCounterAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<D4CCounterAttack> {
      public static final D4CCounterAttack.Type INSTANCE = new D4CCounterAttack.Type();

      @NotNull
      @Override
      protected App<Mu<D4CCounterAttack>, D4CCounterAttack> buildCodec(Instance<D4CCounterAttack> instance) {
         return this.baseDefault(instance, D4CCounterAttack::new);
      }
   }
}
