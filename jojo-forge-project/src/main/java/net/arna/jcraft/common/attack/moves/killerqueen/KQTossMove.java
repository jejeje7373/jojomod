package net.arna.jcraft.common.attack.moves.killerqueen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractTossMove;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class KQTossMove<A extends IAttacker<? extends A, ?>> extends AbstractTossMove<KQTossMove<A>, A> {
   public KQTossMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   public KQTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier);
   }

   public KQTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier, float spreadMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier, spreadMultiplier);
   }

   @NonNull
   @Override
   public MoveType<KQTossMove<A>> getMoveType() {
      return KQTossMove.Type.INSTANCE.cast();
   }

   @Override
   protected void onTossed(A attacker, LivingEntity user, Entity thrown) {
      if (thrown != null) {
         JComponentPlatformUtils.getBombTracker(user).getMainBomb().setBomb(thrown);
      }
   }

   @NonNull
   protected KQTossMove<A> getThis() {
      return this;
   }

   @NonNull
   public KQTossMove<A> copy() {
      return this.copyExtras(
         new KQTossMove<>(
            this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getVelocityMultiplier(), this.getSpreadMultiplier()
         )
      );
   }

   public static class Type extends AbstractTossMove.Type<KQTossMove<?>> {
      public static final KQTossMove.Type INSTANCE = new KQTossMove.Type();

      @NonNull
      @Override
      protected App<Mu<KQTossMove<?>>, KQTossMove<?>> buildCodec(Instance<KQTossMove<?>> instance) {
         return instance.group(this.cooldown(), this.windup(), this.duration(), this.moveDistance(), this.velocityMultiplier(), this.spreadMultiplier())
            .apply(instance, KQTossMove::new);
      }
   }
}
