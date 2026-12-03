package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractTossMove;
import net.arna.jcraft.common.entity.stand.SilverChariotEntity;
import net.minecraft.world.entity.LivingEntity;

public final class SilverChariotTossMove extends AbstractTossMove<SilverChariotTossMove, SilverChariotEntity> {
   public SilverChariotTossMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   public SilverChariotTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier);
   }

   public SilverChariotTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier, float spreadMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier, spreadMultiplier);
   }

   @NonNull
   @Override
   public MoveType<SilverChariotTossMove> getMoveType() {
      return SilverChariotTossMove.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(SilverChariotEntity attacker, LivingEntity user) {
      if (attacker.getMode() == SilverChariotEntity.Mode.ARMORLESS) {
         this.setChargeTime((int)Math.round((double)this.getChargeTime() / 0.67));
      }

      return super.perform(attacker, user);
   }

   @NonNull
   protected SilverChariotTossMove getThis() {
      return this;
   }

   @NonNull
   public SilverChariotTossMove copy() {
      return this.copyExtras(
         new SilverChariotTossMove(
            this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getVelocityMultiplier(), this.getSpreadMultiplier()
         )
      );
   }

   public static class Type extends AbstractTossMove.Type<SilverChariotTossMove> {
      public static final SilverChariotTossMove.Type INSTANCE = new SilverChariotTossMove.Type();

      @NonNull
      @Override
      protected App<Mu<SilverChariotTossMove>, SilverChariotTossMove> buildCodec(Instance<SilverChariotTossMove> instance) {
         return instance.group(this.cooldown(), this.windup(), this.duration(), this.moveDistance(), this.velocityMultiplier(), this.spreadMultiplier())
            .apply(instance, SilverChariotTossMove::new);
      }
   }
}
