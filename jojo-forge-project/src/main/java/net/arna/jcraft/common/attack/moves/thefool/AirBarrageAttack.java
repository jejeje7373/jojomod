package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.minecraft.world.entity.LivingEntity;

public final class AirBarrageAttack<A extends IAttacker<? extends A, ?>> extends AbstractBarrageAttack<AirBarrageAttack<A>, A> {
   public AirBarrageAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, int interval
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval);
   }

   @NonNull
   @Override
   public MoveType<AirBarrageAttack<A>> getMoveType() {
      return AirBarrageAttack.Type.INSTANCE.cast();
   }

   @Override
   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (attacker.hasUser()) {
         LivingEntity user = attacker.getUserOrThrow();
         user.setDeltaMovement(user.getDeltaMovement().scale(0.5).add(0.0, 0.01, 0.0));
         user.hurtMarked = true;
      }
   }

   @NonNull
   protected AirBarrageAttack<A> getThis() {
      return this;
   }

   @NonNull
   public AirBarrageAttack<A> copy() {
      return this.copyExtras(
         new AirBarrageAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getInterval()
         )
      );
   }

   public static class Type extends AbstractBarrageAttack.Type<AirBarrageAttack<?>> {
      public static final AirBarrageAttack.Type INSTANCE = new AirBarrageAttack.Type();

      @NonNull
      @Override
      protected App<Mu<AirBarrageAttack<?>>, AirBarrageAttack<?>> buildCodec(Instance<AirBarrageAttack<?>> instance) {
         return this.barrageDefault(instance, AirBarrageAttack::new);
      }
   }
}
