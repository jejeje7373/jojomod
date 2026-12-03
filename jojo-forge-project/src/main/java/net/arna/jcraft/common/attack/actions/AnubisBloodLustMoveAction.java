package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.common.spec.AnubisSpec;
import net.minecraft.world.entity.LivingEntity;

public class AnubisBloodLustMoveAction extends MoveAction<AnubisBloodLustMoveAction, AnubisSpec> {
   private final boolean resetOnly;

   private AnubisBloodLustMoveAction(boolean resetOnly) {
      this.resetOnly = resetOnly;
   }

   public static AnubisBloodLustMoveAction incrementBloodlust() {
      return new AnubisBloodLustMoveAction(false);
   }

   public static AnubisBloodLustMoveAction resetLastHitTicks() {
      return new AnubisBloodLustMoveAction(true);
   }

   public void perform(AnubisSpec attacker, LivingEntity user, Set<LivingEntity> targets) {
      if (this.resetOnly) {
         attacker.setTicksSinceLastHit(0);
      } else {
         attacker.tryIncrementBloodlust(targets);
      }
   }

   @NonNull
   @Override
   public MoveActionType<AnubisBloodLustMoveAction> getType() {
      return AnubisBloodLustMoveAction.Type.INSTANCE;
   }

   public boolean isResetOnly() {
      return this.resetOnly;
   }

   public static class Type extends MoveActionType<AnubisBloodLustMoveAction> {
      public static final AnubisBloodLustMoveAction.Type INSTANCE = new AnubisBloodLustMoveAction.Type();

      @Override
      public Codec<AnubisBloodLustMoveAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(this.runMoment(), Codec.BOOL.fieldOf("reset_only").forGetter(AnubisBloodLustMoveAction::isResetOnly))
                  .apply(instance, this.apply(AnubisBloodLustMoveAction::new))
         );
      }
   }
}
