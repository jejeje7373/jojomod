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

public final class FrictionSlideMove extends AbstractMove<FrictionSlideMove, SoftAndWetStandEntity> {
   public FrictionSlideMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.dash = true;
   }

   public void onInitiate(SoftAndWetStandEntity attacker) {
      super.onInitiate(attacker);
      attacker.resetMoistureGlide();
      SoftAndWetNetworking.playPlayerAnimation(attacker.getUserOrThrow(), "saw.mgs", this.getDuration());
   }

   public void onDeactivate(SoftAndWetStandEntity attacker) {
      super.onDeactivate(attacker);
      if (attacker.hasUser()) {
         SoftAndWetNetworking.playPlayerAnimation(attacker.getUserOrThrow(), "saw.mgs", 0);
      }
   }

   public void activeTick(SoftAndWetStandEntity attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      attacker.startMoistureGlideSpinIfReady(this.getDuration() - moveStun);
      if (!attacker.level().isClientSide() && attacker.hasUser()) {
         attacker.tickMoistureGlide(attacker.getUserOrThrow());
      }
   }

   @NotNull
   @Override
   public MoveType<FrictionSlideMove> getMoveType() {
      return FrictionSlideMove.Type.INSTANCE;
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      return Set.of();
   }

   @NotNull
   protected FrictionSlideMove getThis() {
      return this;
   }

   @NotNull
   public FrictionSlideMove copy() {
      return this.copyExtras(new FrictionSlideMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<FrictionSlideMove> {
      public static final FrictionSlideMove.Type INSTANCE = new FrictionSlideMove.Type();

      @NotNull
      @Override
      protected App<Mu<FrictionSlideMove>, FrictionSlideMove> buildCodec(Instance<FrictionSlideMove> instance) {
         return this.baseDefault(instance, FrictionSlideMove::new);
      }
   }
}
