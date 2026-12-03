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

public final class StoreBubbleMove extends AbstractMove<StoreBubbleMove, SoftAndWetStandEntity> {
   public StoreBubbleMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<StoreBubbleMove> getMoveType() {
      return StoreBubbleMove.Type.INSTANCE;
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      if (!attacker.level().isClientSide()) {
         attacker.storeOrSendBubble(user);
      }

      return Set.of();
   }

   @Override
   public boolean preventsMoves() {
      return false;
   }

   @NotNull
   protected StoreBubbleMove getThis() {
      return this;
   }

   @NotNull
   public StoreBubbleMove copy() {
      return this.copyExtras(new StoreBubbleMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<StoreBubbleMove> {
      public static final StoreBubbleMove.Type INSTANCE = new StoreBubbleMove.Type();

      @NotNull
      @Override
      protected App<Mu<StoreBubbleMove>, StoreBubbleMove> buildCodec(Instance<StoreBubbleMove> instance) {
         return this.baseDefault(instance, StoreBubbleMove::new);
      }
   }
}
