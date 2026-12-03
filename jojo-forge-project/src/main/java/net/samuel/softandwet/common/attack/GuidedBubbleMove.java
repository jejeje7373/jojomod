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

public final class GuidedBubbleMove extends AbstractMove<GuidedBubbleMove, SoftAndWetStandEntity> {
   public GuidedBubbleMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   public boolean conditionsMet(SoftAndWetStandEntity attacker) {
      return super.conditionsMet(attacker)
         && (
            attacker.getSelectedBubbleKind() != BubbleKind.COLLECT
               || attacker.hasUser() && SoftAndWetBubbleEntity.hasCollectCapacity(attacker.getUserOrThrow())
         );
   }

   @Override
   public boolean preventsMoves() {
      return false;
   }

   @NotNull
   @Override
   public MoveType<GuidedBubbleMove> getMoveType() {
      return GuidedBubbleMove.Type.INSTANCE;
   }

   public void onInitiate(SoftAndWetStandEntity attacker) {
      super.onInitiate(attacker);
      SoftAndWetNetworking.playPlayerAnimation(attacker.getUserOrThrow(), "saw.pl", 20);
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      if (!attacker.level().isClientSide()) {
         attacker.fireGuidedBubble(user);
      }

      return Set.of();
   }

   @NotNull
   protected GuidedBubbleMove getThis() {
      return this;
   }

   @NotNull
   public GuidedBubbleMove copy() {
      return this.copyExtras(new GuidedBubbleMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<GuidedBubbleMove> {
      public static final GuidedBubbleMove.Type INSTANCE = new GuidedBubbleMove.Type();

      @NotNull
      @Override
      protected App<Mu<GuidedBubbleMove>, GuidedBubbleMove> buildCodec(Instance<GuidedBubbleMove> instance) {
         return this.baseDefault(instance, GuidedBubbleMove::new);
      }
   }
}
