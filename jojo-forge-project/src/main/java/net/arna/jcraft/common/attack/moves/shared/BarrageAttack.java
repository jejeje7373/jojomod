package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import org.jetbrains.annotations.NotNull;

public final class BarrageAttack<A extends IAttacker<? extends A, ?>> extends AbstractBarrageAttack<BarrageAttack<A>, A> {
   public BarrageAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, int interval
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval);
   }

   @NotNull
   @Override
   public MoveType<BarrageAttack<A>> getMoveType() {
      return BarrageAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected BarrageAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BarrageAttack<A> copy() {
      return this.copyExtras(
         new BarrageAttack<>(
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

   public static class Type extends AbstractBarrageAttack.Type<BarrageAttack<?>> {
      public static final BarrageAttack.Type INSTANCE = new BarrageAttack.Type();

      @NotNull
      @Override
      protected App<Mu<BarrageAttack<?>>, BarrageAttack<?>> buildCodec(Instance<BarrageAttack<?>> instance) {
         return this.barrageDefault(instance, BarrageAttack::new);
      }
   }
}
