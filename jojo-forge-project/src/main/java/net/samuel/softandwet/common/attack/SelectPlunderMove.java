package net.samuel.softandwet.common.attack;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import org.jetbrains.annotations.NotNull;

public final class SelectPlunderMove extends AbstractMove<SelectPlunderMove, SoftAndWetStandEntity> {
   public SelectPlunderMove(int cooldown, int windup, int duration, float distance) {
      super(cooldown, windup, duration, distance);
   }

   @Override
   public boolean preventsMoves() {
      return false;
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      return Set.of();
   }

   @NotNull
   @Override
   public MoveType<SelectPlunderMove> getMoveType() {
      return SelectPlunderMove.Type.INSTANCE;
   }

   @NotNull
   protected SelectPlunderMove getThis() {
      return this;
   }

   @NotNull
   public SelectPlunderMove copy() {
      return this.copyExtras(new SelectPlunderMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static final class Type extends AbstractMove.Type<SelectPlunderMove> {
      public static final SelectPlunderMove.Type INSTANCE = new SelectPlunderMove.Type();

      @NotNull
      @Override
      protected App<Mu<SelectPlunderMove>, SelectPlunderMove> buildCodec(Instance<SelectPlunderMove> instance) {
         return this.baseDefault(instance, SelectPlunderMove::new);
      }
   }
}
