package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;

public class LungeAction extends MoveAction<LungeAction, IAttacker<?, ?>> {
   private final float factor;
   private final float verticalFactor;
   private boolean onGround = false;
   private boolean notFree = false;

   public LungeAction onGround() {
      this.onGround = true;
      return this;
   }

   public LungeAction isNotFree() {
      this.notFree = true;
      return this;
   }

   public boolean requireOnGround() {
      return this.onGround;
   }

   public boolean requireNotFree() {
      return this.notFree;
   }

   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      if (!this.onGround || user.onGround()) {
         if (this.notFree && attacker instanceof StandEntity<?, ?> stand && stand.isFree()) {
            return;
         }

         JUtils.addVelocity(user, attacker.getBaseEntity().getLookAngle().scale((double)this.factor).add(0.0, (double)this.verticalFactor, 0.0));
      }
   }

   @NonNull
   @Override
   public MoveActionType<LungeAction> getType() {
      return LungeAction.Type.INSTANCE;
   }

   private LungeAction(float factor, float verticalFactor, boolean onGround, boolean notFree) {
      this.factor = factor;
      this.verticalFactor = verticalFactor;
      this.onGround = onGround;
      this.notFree = notFree;
   }

   private LungeAction(float factor, float verticalFactor) {
      this.factor = factor;
      this.verticalFactor = verticalFactor;
   }

   public static LungeAction lunge(float factor, float verticalFactor) {
      return new LungeAction(factor, verticalFactor);
   }

   public float getFactor() {
      return this.factor;
   }

   public float getVerticalFactor() {
      return this.verticalFactor;
   }

   public static class Type extends MoveActionType<LungeAction> {
      public static final LungeAction.Type INSTANCE = new LungeAction.Type();

      @Override
      public Codec<LungeAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(
                     this.runMoment(),
                     Codec.FLOAT.fieldOf("factor").forGetter(LungeAction::getFactor),
                     Codec.FLOAT.fieldOf("vertical_factor").forGetter(LungeAction::getVerticalFactor),
                     Codec.BOOL.optionalFieldOf("on_ground", false).forGetter(LungeAction::requireOnGround),
                     Codec.BOOL.optionalFieldOf("not_free", false).forGetter(LungeAction::requireNotFree)
                  )
                  .apply(instance, this.apply((factor, verticalFactor, onGround, notFree) -> new LungeAction(factor, verticalFactor)))
         );
      }
   }
}
