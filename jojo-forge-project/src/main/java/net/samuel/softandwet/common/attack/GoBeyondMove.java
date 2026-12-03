package net.samuel.softandwet.common.attack;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.util.SoftAndWetNetworking;
import org.jetbrains.annotations.NotNull;

public final class GoBeyondMove extends AbstractMove<GoBeyondMove, SoftAndWetStandEntity> {
   public GoBeyondMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NotNull
   @Override
   public MoveType<GoBeyondMove> getMoveType() {
      return GoBeyondMove.Type.INSTANCE;
   }

   public void onInitiate(SoftAndWetStandEntity attacker) {
      super.onInitiate(attacker);
      SoftAndWetNetworking.playPlayerAnimation(attacker.getUserOrThrow(), "saw.gb", 20);
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      if (!attacker.level().isClientSide()) {
         attacker.fireGoBeyondBubble(user);
      }

      return Set.of();
   }

   @NotNull
   protected GoBeyondMove getThis() {
      return this;
   }

   @NotNull
   public GoBeyondMove copy() {
      return this.copyExtras(new GoBeyondMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<GoBeyondMove> {
      public static final GoBeyondMove.Type INSTANCE = new GoBeyondMove.Type();

      @NotNull
      @Override
      protected App<Mu<GoBeyondMove>, GoBeyondMove> buildCodec(Instance<GoBeyondMove> instance) {
         return this.baseDefault(instance, GoBeyondMove::new);
      }
   }
}
