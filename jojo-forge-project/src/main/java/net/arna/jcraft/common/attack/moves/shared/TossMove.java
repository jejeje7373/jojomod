package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractTossMove;

public final class TossMove<A extends IAttacker<? extends A, ?>> extends AbstractTossMove<TossMove<A>, A> {
   public TossMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   public TossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier);
   }

   public TossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier, float spreadMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier, spreadMultiplier);
   }

   @NonNull
   @Override
   public MoveType<TossMove<A>> getMoveType() {
      return TossMove.Type.INSTANCE.cast();
   }

   @NonNull
   protected TossMove<A> getThis() {
      return this;
   }

   @NonNull
   public TossMove<A> copy() {
      return this.copyExtras(
         new TossMove<>(
            this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getVelocityMultiplier(), this.getSpreadMultiplier()
         )
      );
   }

   public static class Type extends AbstractTossMove.Type<TossMove<?>> {
      public static final TossMove.Type INSTANCE = new TossMove.Type();

      @NonNull
      @Override
      protected App<Mu<TossMove<?>>, TossMove<?>> buildCodec(Instance<TossMove<?>> instance) {
         return instance.group(this.cooldown(), this.windup(), this.duration(), this.moveDistance(), this.velocityMultiplier(), this.spreadMultiplier())
            .apply(instance, TossMove::new);
      }
   }
}
