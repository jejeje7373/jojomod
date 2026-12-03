package net.arna.jcraft.common.attack.moves.purplehaze;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.world.entity.LivingEntity;

public class PlayMove<A extends StandEntity<? extends A, ?>> extends AbstractMove<PlayMove<A>, A> {
   public PlayMove(int cooldown, int windup, int duration) {
      super(cooldown, windup, duration, 0.0F);
   }

   @NonNull
   @Override
   public MoveType<PlayMove<A>> getMoveType() {
      return PlayMove.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      attacker.setCurrentMove(null);
      attacker.setMoveStun(0);
      attacker.desummon();
      return Set.of();
   }

   @NonNull
   protected PlayMove<A> getThis() {
      return this;
   }

   @NonNull
   public PlayMove<A> copy() {
      return this.copyExtras(new PlayMove<>(this.getCooldown(), this.getWindup(), this.getDuration()));
   }

   public static class Type extends AbstractMove.Type<PlayMove<?>> {
      public static final PlayMove.Type INSTANCE = new PlayMove.Type();

      @NonNull
      @Override
      protected App<Mu<PlayMove<?>>, PlayMove<?>> buildCodec(Instance<PlayMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown(), this.windup(), this.duration()).apply(instance, this.applyExtras(PlayMove::new));
      }
   }
}
