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

public final class BubbleTrapMove extends AbstractMove<BubbleTrapMove, SoftAndWetStandEntity> {
   public BubbleTrapMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<BubbleTrapMove> getMoveType() {
      return BubbleTrapMove.Type.INSTANCE;
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      if (!attacker.level().isClientSide()) {
         attacker.spawnBubbleBarricade(user);
      }

      return Set.of();
   }

   @NotNull
   protected BubbleTrapMove getThis() {
      return this;
   }

   @NotNull
   public BubbleTrapMove copy() {
      return this.copyExtras(new BubbleTrapMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<BubbleTrapMove> {
      public static final BubbleTrapMove.Type INSTANCE = new BubbleTrapMove.Type();

      @NotNull
      @Override
      protected App<Mu<BubbleTrapMove>, BubbleTrapMove> buildCodec(Instance<BubbleTrapMove> instance) {
         return this.baseDefault(instance, BubbleTrapMove::new);
      }
   }
}
