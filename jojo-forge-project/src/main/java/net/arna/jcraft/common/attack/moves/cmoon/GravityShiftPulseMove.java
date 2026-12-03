package net.arna.jcraft.common.attack.moves.cmoon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class GravityShiftPulseMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<GravityShiftPulseMove<A>, A> {
   private final int radius;

   public GravityShiftPulseMove(int cooldown, int windup, int duration, float moveDistance, int radius) {
      super(cooldown, windup, duration, moveDistance);
      this.radius = radius;
   }

   @NotNull
   @Override
   public MoveType<GravityShiftPulseMove<A>> getMoveType() {
      return GravityShiftPulseMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      JComponentPlatformUtils.getGravityShift(user).startDirectional(this.radius);
      return Set.of();
   }

   @NonNull
   protected GravityShiftPulseMove<A> getThis() {
      return this;
   }

   @NonNull
   public GravityShiftPulseMove<A> copy() {
      return this.copyExtras(new GravityShiftPulseMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), 16));
   }

   public int getRadius() {
      return this.radius;
   }

   public static class Type extends AbstractMove.Type<GravityShiftPulseMove<?>> {
      public static final GravityShiftPulseMove.Type INSTANCE = new GravityShiftPulseMove.Type();

      @NotNull
      @Override
      protected App<Mu<GravityShiftPulseMove<?>>, GravityShiftPulseMove<?>> buildCodec(Instance<GravityShiftPulseMove<?>> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("radius").forGetter(GravityShiftPulseMove::getRadius)
            )
            .apply(instance, this.applyExtras(GravityShiftPulseMove::new));
      }
   }
}
