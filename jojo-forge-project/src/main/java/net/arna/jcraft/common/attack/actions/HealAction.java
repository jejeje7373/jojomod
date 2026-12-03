package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.minecraft.world.entity.LivingEntity;

public class HealAction extends MoveAction<HealAction, IAttacker<?, ?>> {
   private final float amount;

   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      for (LivingEntity target : targets) {
         target.heal(this.amount);
      }
   }

   @NonNull
   @Override
   public MoveActionType<HealAction> getType() {
      return HealAction.Type.INSTANCE;
   }

   public float getAmount() {
      return this.amount;
   }

   private HealAction(float amount) {
      this.amount = amount;
   }

   public static HealAction heal(float amount) {
      return new HealAction(amount);
   }

   public static final class Type extends MoveActionType<HealAction> {
      public static final HealAction.Type INSTANCE = new HealAction.Type();

      @Override
      public Codec<HealAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(this.runMoment(), Codec.FLOAT.fieldOf("amount").forGetter(HealAction::getAmount))
                  .apply(instance, this.apply(duration -> HealAction.heal(duration)))
         );
      }

      private Type() {
      }
   }
}
