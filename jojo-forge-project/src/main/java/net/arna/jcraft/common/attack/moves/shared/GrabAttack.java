package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.moves.AbstractGrabAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.util.StandAnimationState;

public final class GrabAttack<A extends IAttacker<A, S>, S extends Enum<S> & StandAnimationState<A>> extends AbstractGrabAttack<GrabAttack<A, S>, A, S> {
   public GrabAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      AbstractMove<?, ? super A> hitMove,
      StateContainer<S> hitState,
      int grabDuration,
      double grabOffset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMove, hitState, grabDuration, grabOffset);
   }

   public GrabAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      AbstractMove<?, ? super A> hitMove,
      StateContainer<S> hitState
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMove, hitState);
   }

   @NonNull
   @Override
   public MoveType<GrabAttack<A, S>> getMoveType() {
      return GrabAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected GrabAttack<A, S> getThis() {
      return this;
   }

   @NonNull
   public GrabAttack<A, S> copy() {
      return this.copyExtras(
         new GrabAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getHitMove(),
            this.getHitState(),
            this.getGrabDuration(),
            this.getGrabOffset()
         )
      );
   }

   public static class Type extends AbstractGrabAttack.Type<GrabAttack<?, ?>> {
      public static final GrabAttack.Type INSTANCE = new GrabAttack.Type();

      @NonNull
      @Override
      protected App<Mu<GrabAttack<?, ?>>, GrabAttack<?, ?>> buildCodec(Instance<GrabAttack<?, ?>> instance) {
         return this.grabFullDefault(
            instance,
            (cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMove, hitState, grabDuration, grabOffset) -> new GrabAttack(
                  cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMove, hitState, grabDuration, grabOffset
               )
         );
      }
   }
}
