package net.arna.jcraft.common.attack.moves.purplehaze.distortion;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.minecraft.world.entity.LivingEntity;

public class DistortionMove<A extends AbstractPurpleHazeEntity<? extends A, ?>> extends AbstractMove<DistortionMove<A>, A> {
   public DistortionMove(int cooldown) {
      super(cooldown, 0, 0, 0.0F);
   }

   @NonNull
   @Override
   public MoveType<DistortionMove<A>> getMoveType() {
      return DistortionMove.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      attacker.nextPoisonType();
      return Set.of();
   }

   @NonNull
   protected DistortionMove<A> getThis() {
      return this;
   }

   @NonNull
   public DistortionMove<A> copy() {
      return this.copyExtras(new DistortionMove<>(this.getCooldown()));
   }

   public static class Type extends AbstractMove.Type<DistortionMove<?>> {
      public static final DistortionMove.Type INSTANCE = new DistortionMove.Type();

      @NonNull
      @Override
      protected App<Mu<DistortionMove<?>>, DistortionMove<?>> buildCodec(Instance<DistortionMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown()).apply(instance, this.applyExtras(DistortionMove::new));
      }
   }
}
