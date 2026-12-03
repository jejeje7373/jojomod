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

public final class PlunderMove extends AbstractMove<PlunderMove, SoftAndWetStandEntity> {
   public PlunderMove(int cooldown, int windup, int duration, float moveDistance) {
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
   public MoveType<PlunderMove> getMoveType() {
      return PlunderMove.Type.INSTANCE;
   }

   public void onInitiate(SoftAndWetStandEntity attacker) {
      super.onInitiate(attacker);
      SoftAndWetNetworking.playPlayerAnimation(attacker.getUserOrThrow(), "saw.pl", 20);
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      return attacker.performPlunder(user);
   }

   @NotNull
   protected PlunderMove getThis() {
      return this;
   }

   @NotNull
   public PlunderMove copy() {
      return this.copyExtras(new PlunderMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<PlunderMove> {
      public static final PlunderMove.Type INSTANCE = new PlunderMove.Type();

      @NotNull
      @Override
      protected App<Mu<PlunderMove>, PlunderMove> buildCodec(Instance<PlunderMove> instance) {
         return this.baseDefault(instance, PlunderMove::new);
      }
   }
}
