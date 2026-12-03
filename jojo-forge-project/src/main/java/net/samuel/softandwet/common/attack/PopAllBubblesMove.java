package net.samuel.softandwet.common.attack;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import org.jetbrains.annotations.NotNull;

public final class PopAllBubblesMove extends AbstractMove<PopAllBubblesMove, SoftAndWetStandEntity> {
   public PopAllBubblesMove(int cooldown, int windup, int duration, float distance) {
      super(cooldown, windup, duration, distance);
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      if (user instanceof ServerPlayer player) {
         SoftAndWetStandEntity.popAllBubbles(player);
      }

      return Set.of();
   }

   @Override
   public boolean preventsMoves() {
      return false;
   }

   @NotNull
   @Override
   public MoveType<PopAllBubblesMove> getMoveType() {
      return PopAllBubblesMove.Type.INSTANCE;
   }

   @NotNull
   protected PopAllBubblesMove getThis() {
      return this;
   }

   @NotNull
   public PopAllBubblesMove copy() {
      return this.copyExtras(new PopAllBubblesMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static final class Type extends AbstractMove.Type<PopAllBubblesMove> {
      public static final PopAllBubblesMove.Type INSTANCE = new PopAllBubblesMove.Type();

      @NotNull
      @Override
      protected App<Mu<PopAllBubblesMove>, PopAllBubblesMove> buildCodec(Instance<PopAllBubblesMove> instance) {
         return this.baseDefault(instance, PopAllBubblesMove::new);
      }
   }
}
