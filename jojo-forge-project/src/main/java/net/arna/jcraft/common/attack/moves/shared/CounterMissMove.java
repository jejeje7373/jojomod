package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.world.entity.LivingEntity;

public final class CounterMissMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<CounterMissMove<A>, A> {
   public CounterMissMove(int duration) {
      super(0, duration + 1, duration, 1.0F);
   }

   @NonNull
   @Override
   public MoveType<CounterMissMove<A>> getMoveType() {
      return CounterMissMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      return Set.of();
   }

   @NonNull
   protected CounterMissMove<A> getThis() {
      return this;
   }

   @NonNull
   public CounterMissMove<A> copy() {
      return this.copyExtras(new CounterMissMove<>(this.getDuration()));
   }

   public static class Type extends AbstractMove.Type<CounterMissMove<?>> {
      public static final CounterMissMove.Type INSTANCE = new CounterMissMove.Type();

      @NonNull
      @Override
      protected App<Mu<CounterMissMove<?>>, CounterMissMove<?>> buildCodec(Instance<CounterMissMove<?>> instance) {
         return instance.group(this.extras(), this.duration()).apply(instance, this.applyExtras(CounterMissMove::new));
      }
   }
}
