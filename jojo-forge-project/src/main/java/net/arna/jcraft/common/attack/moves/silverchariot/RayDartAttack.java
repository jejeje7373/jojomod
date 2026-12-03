package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.minecraft.world.entity.LivingEntity;

public final class RayDartAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<RayDartAttack<A>, A> {
   public RayDartAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.ranged = true;
      this.mobilityType = MobilityType.DASH;
   }

   @NonNull
   @Override
   public MoveType<RayDartAttack<A>> getMoveType() {
      return RayDartAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      LivingEntity user = attacker.getUser();
      if (user != null && user.onGround()) {
         user.setDeltaMovement(user.getDeltaMovement().add(getRotVec(attacker).scale(1.0)));
         user.hurtMarked = true;
      }
   }

   @NonNull
   protected RayDartAttack<A> getThis() {
      return this;
   }

   @NonNull
   public RayDartAttack<A> copy() {
      return this.copyExtras(
         new RayDartAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<RayDartAttack<?>> {
      public static final RayDartAttack.Type INSTANCE = new RayDartAttack.Type();

      @NonNull
      @Override
      protected App<Mu<RayDartAttack<?>>, RayDartAttack<?>> buildCodec(Instance<RayDartAttack<?>> instance) {
         return this.attackDefault(instance, RayDartAttack::new);
      }
   }
}
