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

public final class CommandCollectBubblesMove extends AbstractMove<CommandCollectBubblesMove, SoftAndWetStandEntity> {
   public CommandCollectBubblesMove(int cooldown, int windup, int duration, float distance) {
      super(cooldown, windup, duration, distance);
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      SoftAndWetStandEntity.commandCollectBubbles(user);
      return Set.of();
   }

   @Override
   public boolean preventsMoves() {
      return false;
   }

   @NotNull
   @Override
   public MoveType<CommandCollectBubblesMove> getMoveType() {
      return CommandCollectBubblesMove.Type.INSTANCE;
   }

   @NotNull
   protected CommandCollectBubblesMove getThis() {
      return this;
   }

   @NotNull
   public CommandCollectBubblesMove copy() {
      return this.copyExtras(new CommandCollectBubblesMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static final class Type extends AbstractMove.Type<CommandCollectBubblesMove> {
      public static final CommandCollectBubblesMove.Type INSTANCE = new CommandCollectBubblesMove.Type();

      @NotNull
      @Override
      protected App<Mu<CommandCollectBubblesMove>, CommandCollectBubblesMove> buildCodec(Instance<CommandCollectBubblesMove> instance) {
         return this.baseDefault(instance, CommandCollectBubblesMove::new);
      }
   }
}
