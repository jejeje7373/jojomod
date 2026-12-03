package net.arna.jcraft.api.attack.moves;

import com.mojang.datafixers.Products.P7;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Function5;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.minecraft.world.entity.LivingEntity;

public abstract class AbstractHoldableMove<T extends AbstractHoldableMove<T, A>, A extends IAttacker<A, ?>> extends AbstractMove<T, A> {
   protected boolean setMoveStun = false;
   private final int minimumCharge;
   private int chargeTime = 0;

   protected AbstractHoldableMove(int cooldown, int windup, int duration, float moveDistance, int minimumCharge) {
      super(cooldown, windup, duration, moveDistance);
      this.minimumCharge = minimumCharge;
      this.withHoldable();
   }

   public T shouldSetMoveStun() {
      this.setMoveStun = true;
      return this.getThis();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      this.chargeTime = 0;
   }

   private boolean sameMove(A attacker, MoveInputType type) {
      return type.getMoveClass() == this.getMoveClass();
   }

   @Override
   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      boolean charged = moveStun <= this.getDuration() - this.minimumCharge;
      this.chargeTime++;
      if (moveStun == 1 || charged && (!attacker.isHolding() || !this.sameMove(attacker, attacker.getHoldingType()))) {
         this.followUp(attacker);
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      return Set.of();
   }

   @Override
   public void onUserMoveInput(A attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
      if (!pressed && moveInitiated && this.sameMove(attacker, type)) {
         this.onRelease(attacker);
      }
   }

   protected void onRelease(A attacker) {
      if (attacker.getMoveStun() <= this.getDuration() - this.minimumCharge) {
         this.followUp(attacker);
      }
   }

   private void followUp(A attacker) {
      attacker.getMoveMap().initiateFollowup(attacker, this.getThis(), this.setMoveStun, this.chargeTime);
   }

   public boolean isSetMoveStun() {
      return this.setMoveStun;
   }

   public int getMinimumCharge() {
      return this.minimumCharge;
   }

   @Override
   public int getChargeTime() {
      return this.chargeTime;
   }

   protected abstract static class Type<M extends AbstractHoldableMove<? extends M, ?>> extends AbstractMove.Type<M> {
      protected RecordCodecBuilder<M, Integer> minimumCharge() {
         return Codec.INT.fieldOf("minimum_charge").forGetter(AbstractHoldableMove::getMinimumCharge);
      }

      protected RecordCodecBuilder<M, Boolean> setMoveStun() {
         return Codec.BOOL.optionalFieldOf("set_move_stun", true).forGetter(AbstractHoldableMove::isSetMoveStun);
      }

      protected P7<Mu<M>, BaseMoveExtras, Integer, Integer, Integer, Float, Integer, Boolean> holdableDefault(Instance<M> instance) {
         return this.baseDefault(instance).and(instance.group(this.minimumCharge(), this.setMoveStun()));
      }

      protected App<Mu<M>, M> holdableDefault(Instance<M> instance, Function5<Integer, Integer, Integer, Float, Integer, M> function) {
         return this.holdableDefault(instance).apply(instance, this.applyExtras((cooldown, windup, duration, moveDistance, minimumCharge, setMoveStun) -> {
            M move = (M)function.apply(cooldown, windup, duration, moveDistance, minimumCharge);
            if (setMoveStun) {
               move.shouldSetMoveStun();
            }

            return move;
         }));
      }
   }
}
