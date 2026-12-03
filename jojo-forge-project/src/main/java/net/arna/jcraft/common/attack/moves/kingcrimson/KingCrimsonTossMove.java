package net.arna.jcraft.common.attack.moves.kingcrimson;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractTossMove;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.minecraft.world.entity.LivingEntity;

public final class KingCrimsonTossMove extends AbstractTossMove<KingCrimsonTossMove, KingCrimsonEntity> {
   public KingCrimsonTossMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   public KingCrimsonTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier);
   }

   public KingCrimsonTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier, float spreadMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier, spreadMultiplier);
   }

   @NonNull
   @Override
   public MoveType<KingCrimsonTossMove> getMoveType() {
      return KingCrimsonTossMove.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(KingCrimsonEntity attacker, LivingEntity user) {
      if (attacker.getTETime() > 0) {
         TimeEraseMove te = attacker.getTimeEraseMove();
         if (te != null) {
            te.cancelTE(attacker);
         }
      }

      return super.perform(attacker, user);
   }

   @NonNull
   protected KingCrimsonTossMove getThis() {
      return this;
   }

   @NonNull
   public KingCrimsonTossMove copy() {
      return this.copyExtras(
         new KingCrimsonTossMove(
            this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getVelocityMultiplier(), this.getSpreadMultiplier()
         )
      );
   }

   public static class Type extends AbstractTossMove.Type<KingCrimsonTossMove> {
      public static final KingCrimsonTossMove.Type INSTANCE = new KingCrimsonTossMove.Type();

      @NonNull
      @Override
      protected App<Mu<KingCrimsonTossMove>, KingCrimsonTossMove> buildCodec(Instance<KingCrimsonTossMove> instance) {
         return instance.group(this.cooldown(), this.windup(), this.duration(), this.moveDistance(), this.velocityMultiplier(), this.spreadMultiplier())
            .apply(instance, KingCrimsonTossMove::new);
      }
   }
}
