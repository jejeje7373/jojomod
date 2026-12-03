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
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class GravityShiftMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<GravityShiftMove<A>, A> {
   public GravityShiftMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<GravityShiftMove<A>> getMoveType() {
      return GravityShiftMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      JComponentPlatformUtils.getGravityShift(user).startRadial();
      return Set.of();
   }

   @NonNull
   protected GravityShiftMove<A> getThis() {
      return this;
   }

   @NonNull
   public GravityShiftMove<A> copy() {
      return this.copyExtras(new GravityShiftMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<GravityShiftMove<?>> {
      public static final GravityShiftMove.Type INSTANCE = new GravityShiftMove.Type();

      @NotNull
      @Override
      protected App<Mu<GravityShiftMove<?>>, GravityShiftMove<?>> buildCodec(Instance<GravityShiftMove<?>> instance) {
         return this.baseDefault(instance, GravityShiftMove::new);
      }
   }
}
