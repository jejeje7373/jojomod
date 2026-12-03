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

public final class NoOpMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<NoOpMove<A>, A> {
   public NoOpMove() {
      this(0, 0, 0.0F);
   }

   public NoOpMove(int cooldown, int duration, float moveDistance) {
      super(cooldown, duration + 1, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<NoOpMove<A>> getMoveType() {
      return NoOpMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      return Set.of();
   }

   @NonNull
   protected NoOpMove<A> getThis() {
      return this;
   }

   @NonNull
   public NoOpMove<A> copy() {
      return this.copyExtras(new NoOpMove<>(this.getCooldown(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<NoOpMove<?>> {
      public static final NoOpMove.Type INSTANCE = new NoOpMove.Type();

      @NonNull
      @Override
      protected App<Mu<NoOpMove<?>>, NoOpMove<?>> buildCodec(Instance<NoOpMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown(), this.duration(), this.moveDistance())
            .apply(instance, this.applyExtras((cooldown, duration, moveDistance) -> new NoOpMove(cooldown, duration, moveDistance)));
      }
   }
}
