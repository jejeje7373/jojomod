package net.arna.jcraft.api.attack.moves;

import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

public abstract class AbstractCounterAttack<T extends AbstractCounterAttack<T, A>, A extends IAttacker<? extends A, ?>> extends AbstractMove<T, A> {
   protected AbstractCounterAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.counter = true;
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      if (attacker instanceof StandEntity<?, ?> stand && stand.isFree()) {
         stand.setFree(false);
      }

      return Set.of();
   }

   public abstract void whiff(@NonNull A var1, @NonNull LivingEntity var2);

   public boolean canCounter(DamageSource source, float amount) {
      return amount < 1.0F && !source.is(JDamageSources.STAND)
         ? false
         : !source.is(DamageTypeTags.IS_PROJECTILE) && !source.is(JDamageSources.PHPOISON) && !source.is(JDamageSources.WHITE_SNAKE_POISON);
   }

   public void counter(@NonNull A attacker, Entity countered, DamageSource counteredDamageSource) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else {
         attacker.setMoveStun(0);
         attacker.setCurrentMove(null);
      }
   }

   public static void handleCounter(LivingEntity living, DamageSource source, float amount, CallbackInfo info) {
      StandEntity<?, ?> stand = JUtils.getStand(living);
      if (stand != null) {
         AbstractMove<?, ?> attack = stand.getCurrentMove();
         if (attack != null && attack.isCounter() && stand.getMoveStun() < attack.getDuration() - attack.getWindup()) {
            AbstractCounterAttack counter = (AbstractCounterAttack)attack;
            if (counter.canCounter(source, amount)) {
               Entity causingEntity = source.getEntity();
               if (causingEntity != null) {
                  counter.counter(stand, causingEntity, source);
                  living.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
                  info.cancel();
               }
            }
         }
      }
   }
}
