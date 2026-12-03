package net.arna.jcraft.api.attack.moves;

import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public abstract class AbstractChargeAttack<T extends AbstractChargeAttack<T, A, S>, A extends StandEntity<A, S>, S extends Enum<S> & StandAnimationState<A>>
   extends AbstractSimpleAttack<T, A> {
   protected final S hitAnimState;

   protected AbstractChargeAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, S hitAnimState
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.hitAnimState = hitAnimState;
      this.charge = true;
      this.ranged = true;
      this.withBackstab(false);
   }

   public boolean shouldPerform(A attacker, int moveStun) {
      return this.hasWindupPassed(attacker, moveStun);
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (!targets.isEmpty()) {
         this.endCharge(attacker);
      }

      return targets;
   }

   protected void endCharge(A attacker) {
      attacker.setCurrentMove(null);
      attacker.setMoveStun(10);
      attacker.setState(this.hitAnimState);
   }

   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      this.tickChargeAttack(attacker, this.shouldPerform(attacker, moveStun), this.getMoveDistance(), this.getWindupPoint());
   }

   protected Vec3 advanceChargePos(StandEntity<?, ?> attacker, float moveDistance, int windupPoint) {
      return attacker.position().add(getRotVec(attacker).scale((double)(moveDistance / (float)windupPoint)));
   }

   protected void tickChargeAttack(StandEntity<A, S> attacker, boolean shouldPerform, float moveDistance, int windupPoint) {
      if (shouldPerform) {
         Vec3 newPos = this.advanceChargePos(attacker, moveDistance, windupPoint);
         attacker.setFreePos(new Vector3f((float)newPos.x, (float)newPos.y, (float)newPos.z));
         attacker.setFree(true);
      } else {
         prepDetachmentMove(attacker, attacker.getUserOrThrow());
      }
   }

   public static void prepDetachmentMove(StandEntity<?, ?> attacker, LivingEntity user) {
      attacker.setPos(user.position());
      attacker.setYHeadRot(user.getYHeadRot());
      attacker.setYBodyRot(user.getYHeadRot());
      attacker.setRotationOffset(90.0F);
   }

   protected Vec3 getOffsetForwardPos(A attacker, Vec3 offsetHeightPos, Vec3 upVec, Vec3 rotVec) {
      return offsetHeightPos.add(rotVec);
   }

   public S getHitAnimState() {
      return this.hitAnimState;
   }
}
