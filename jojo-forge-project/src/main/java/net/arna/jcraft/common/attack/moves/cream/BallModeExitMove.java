package net.arna.jcraft.common.attack.moves.cream;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class BallModeExitMove extends AbstractMove<BallModeExitMove, CreamEntity> {
   public BallModeExitMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<BallModeExitMove> getMoveType() {
      return BallModeExitMove.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(CreamEntity attacker, LivingEntity user) {
      attacker.endHalfBall();
      return Set.of();
   }

   @NonNull
   protected BallModeExitMove getThis() {
      return this;
   }

   @NonNull
   public BallModeExitMove copy() {
      return this.copyExtras(new BallModeExitMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<BallModeExitMove> {
      public static final BallModeExitMove.Type INSTANCE = new BallModeExitMove.Type();

      @NotNull
      @Override
      protected App<Mu<BallModeExitMove>, BallModeExitMove> buildCodec(Instance<BallModeExitMove> instance) {
         return this.baseDefault(instance, BallModeExitMove::new);
      }
   }
}
