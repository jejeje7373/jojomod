package net.arna.jcraft.common.attack.moves.cream;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.minecraft.world.entity.LivingEntity;

public class DetachChargeMove extends AbstractSurpriseMove<DetachChargeMove> {
   public DetachChargeMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<DetachChargeMove> getMoveType() {
      return DetachChargeMove.Type.INSTANCE;
   }

   @Override
   public void onInitiate(CreamEntity attacker) {
      super.onInitiate(attacker);
      LivingEntity user = attacker.getUser();
      if (user != null) {
         attacker.endHalfBall();
         this.outPos = user.position().toVector3f();
         this.outDir = user.getLookAngle().scale(0.75).toVector3f();
      }
   }

   @NonNull
   protected DetachChargeMove getThis() {
      return this;
   }

   @NonNull
   public DetachChargeMove copy() {
      return this.copyExtras(new DetachChargeMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<DetachChargeMove> {
      public static final DetachChargeMove.Type INSTANCE = new DetachChargeMove.Type();

      @NonNull
      @Override
      protected App<Mu<DetachChargeMove>, DetachChargeMove> buildCodec(Instance<DetachChargeMove> instance) {
         return this.baseDefault(instance, DetachChargeMove::new);
      }
   }
}
