package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractChargeAttack;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.world.entity.LivingEntity;

public final class CleaveAttack<A extends StandEntity<? extends A, ?>> extends AbstractSimpleAttack<CleaveAttack<A>, A> {
   public CleaveAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.hitSpark = JParticleType.HIT_SPARK_2;
   }

   @NonNull
   @Override
   public MoveType<CleaveAttack<A>> getMoveType() {
      return CleaveAttack.Type.INSTANCE.cast();
   }

   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      LivingEntity user = attacker.getUserOrThrow();
      AbstractChargeAttack.prepDetachmentMove(attacker, user);
      attacker.setFreePos(user.position().add(attacker.getUserOrThrow().getLookAngle().scale(1.5)).toVector3f());
      attacker.setFree(true);
   }

   @NonNull
   protected CleaveAttack<A> getThis() {
      return this;
   }

   @NonNull
   public CleaveAttack<A> copy() {
      return this.copyExtras(
         new CleaveAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<CleaveAttack<?>> {
      public static final CleaveAttack.Type INSTANCE = new CleaveAttack.Type();

      @NonNull
      @Override
      protected App<Mu<CleaveAttack<?>>, CleaveAttack<?>> buildCodec(Instance<CleaveAttack<?>> instance) {
         return this.attackDefault(instance, CleaveAttack::new);
      }
   }
}
