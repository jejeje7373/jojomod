package net.samuel.softandwet.common.attack;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import org.jetbrains.annotations.NotNull;

public final class BubbleCaptureMove extends AbstractMove<BubbleCaptureMove, SoftAndWetStandEntity> {
   public BubbleCaptureMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.grab = true;
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      return attacker.captureInBubble(user);
   }

   @NotNull
   @Override
   public MoveType<BubbleCaptureMove> getMoveType() {
      return BubbleCaptureMove.Type.INSTANCE;
   }

   @NotNull
   protected BubbleCaptureMove getThis() {
      return this;
   }

   @NotNull
   public BubbleCaptureMove copy() {
      return this.copyExtras(new BubbleCaptureMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<BubbleCaptureMove> {
      public static final BubbleCaptureMove.Type INSTANCE = new BubbleCaptureMove.Type();

      @NotNull
      @Override
      protected App<Mu<BubbleCaptureMove>, BubbleCaptureMove> buildCodec(Instance<BubbleCaptureMove> instance) {
         return this.baseDefault(instance, BubbleCaptureMove::new);
      }
   }
}
