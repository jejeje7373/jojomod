package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractTimeStopMove;
import net.arna.jcraft.api.serverconfig.IntOption;
import net.arna.jcraft.api.stand.StandEntity;
import org.jetbrains.annotations.NotNull;

public final class TimeStopMove<A extends StandEntity<? extends A, ?>> extends AbstractTimeStopMove<TimeStopMove<A>, A> {
   public TimeStopMove(int cooldown, int windup, int duration, Either<Integer, IntOption> timeStopDuration) {
      super(cooldown, windup, duration, 1.0F, timeStopDuration);
   }

   @NotNull
   @Override
   public MoveType<TimeStopMove<A>> getMoveType() {
      return TimeStopMove.Type.INSTANCE.cast();
   }

   @NonNull
   protected TimeStopMove<A> getThis() {
      return this;
   }

   @NonNull
   public TimeStopMove<A> copy() {
      return this.copyExtras(new TimeStopMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getTimeStopDuration()));
   }

   public static class Type extends AbstractTimeStopMove.Type<TimeStopMove<?>> {
      public static final TimeStopMove.Type INSTANCE = new TimeStopMove.Type();

      @NotNull
      @Override
      protected App<Mu<TimeStopMove<?>>, TimeStopMove<?>> buildCodec(Instance<TimeStopMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown(), this.windup(), this.duration(), this.timeStopDuration())
            .apply(instance, this.applyExtras(TimeStopMove::new));
      }
   }
}
