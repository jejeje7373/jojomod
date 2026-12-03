package net.samuel.softandwet.common.attack;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.util.SoftAndWetNetworking;
import org.jetbrains.annotations.NotNull;

public final class ExplosiveBubbleMove extends AbstractMove<ExplosiveBubbleMove, SoftAndWetStandEntity> {
   public ExplosiveBubbleMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   public void onInitiate(SoftAndWetStandEntity attacker) {
      super.onInitiate(attacker);
      SoftAndWetNetworking.playPlayerAnimation(attacker.getUserOrThrow(), "saw.pl", 20);
   }

   public boolean conditionsMet(SoftAndWetStandEntity attacker) {
      return super.conditionsMet(attacker)
         && (
            attacker.getSelectedBubbleKind() != BubbleKind.COLLECT
               || attacker.hasUser() && SoftAndWetBubbleEntity.hasCollectCapacity(attacker.getUserOrThrow())
         );
   }

   @NotNull
   @Override
   public MoveType<ExplosiveBubbleMove> getMoveType() {
      return ExplosiveBubbleMove.Type.INSTANCE;
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      if (!attacker.level().isClientSide()) {
         attacker.fireUltimatePlunder(user);
      }

      return Set.of();
   }

   @NotNull
   protected ExplosiveBubbleMove getThis() {
      return this;
   }

   @NotNull
   public ExplosiveBubbleMove copy() {
      return this.copyExtras(new ExplosiveBubbleMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<ExplosiveBubbleMove> {
      public static final ExplosiveBubbleMove.Type INSTANCE = new ExplosiveBubbleMove.Type();

      @NotNull
      @Override
      protected App<Mu<ExplosiveBubbleMove>, ExplosiveBubbleMove> buildCodec(Instance<ExplosiveBubbleMove> instance) {
         return this.baseDefault(instance, ExplosiveBubbleMove::new);
      }
   }
}
