package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractHoldableMove;

public final class SimpleHoldableMove<A extends IAttacker<A, ?>> extends AbstractHoldableMove<SimpleHoldableMove<A>, A> {
   public SimpleHoldableMove(int cooldown, int windup, int duration, float moveDistance, int minimumCharge) {
      super(cooldown, windup, duration, moveDistance, minimumCharge);
   }

   @NonNull
   @Override
   public MoveType<SimpleHoldableMove<A>> getMoveType() {
      return SimpleHoldableMove.Type.INSTANCE.cast();
   }

   @NonNull
   protected SimpleHoldableMove<A> getThis() {
      return this;
   }

   @NonNull
   public SimpleHoldableMove<A> copy() {
      SimpleHoldableMove<A> copy = new SimpleHoldableMove<>(
         this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getMinimumCharge()
      );
      if (this.setMoveStun) {
         copy.shouldSetMoveStun();
      }

      return this.copyExtras(copy);
   }

   public static class Type extends AbstractHoldableMove.Type<SimpleHoldableMove<?>> {
      public static final SimpleHoldableMove.Type INSTANCE = new SimpleHoldableMove.Type();

      @NonNull
      @Override
      protected App<Mu<SimpleHoldableMove<?>>, SimpleHoldableMove<?>> buildCodec(Instance<SimpleHoldableMove<?>> instance) {
         return this.holdableDefault(instance, SimpleHoldableMove::new);
      }
   }
}
