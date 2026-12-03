package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.world.entity.LivingEntity;

public final class PilotModeMove<A extends StandEntity<? extends A, ?>> extends AbstractMove<PilotModeMove<A>, A> {
   public PilotModeMove(int cooldown) {
      super(cooldown, 0, 0, 0.0F);
   }

   @NonNull
   @Override
   public MoveType<PilotModeMove<A>> getMoveType() {
      return PilotModeMove.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      attacker.togglePilotMode();
      return Set.of();
   }

   @NonNull
   protected PilotModeMove<A> getThis() {
      return this;
   }

   @NonNull
   public PilotModeMove<A> copy() {
      return this.copyExtras(new PilotModeMove<>(this.getCooldown()));
   }

   public static class Type extends AbstractMove.Type<PilotModeMove<?>> {
      public static final PilotModeMove.Type INSTANCE = new PilotModeMove.Type();

      @NonNull
      @Override
      protected App<Mu<PilotModeMove<?>>, PilotModeMove<?>> buildCodec(Instance<PilotModeMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown()).apply(instance, this.applyExtras(PilotModeMove::new));
      }
   }
}
