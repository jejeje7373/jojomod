package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class CircleSlashAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<CircleSlashAttack<A>, A> {
   private final float originalDamage;

   public CircleSlashAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.originalDamage = damage;
   }

   @NonNull
   @Override
   public MoveType<CircleSlashAttack<A>> getMoveType() {
      return CircleSlashAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      this.withDamage(this.originalDamage);
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      this.withDamage(this.originalDamage + (float)this.getChargeTime() / 10.0F * 0.75F);
      double launchMultiplier = (double)(this.getDamage() / 5.0F);

      for (LivingEntity living : targets) {
         Vec3 launchVec = living.position().subtract(user.position()).normalize().scale(launchMultiplier);
         JUtils.addVelocity(living, launchVec.x, launchVec.y + 0.2, launchVec.z);
      }

      return targets;
   }

   @NonNull
   protected CircleSlashAttack<A> getThis() {
      return this;
   }

   @NonNull
   public CircleSlashAttack<A> copy() {
      return this.copyExtras(
         new CircleSlashAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<CircleSlashAttack<?>> {
      public static final CircleSlashAttack.Type INSTANCE = new CircleSlashAttack.Type();

      @NonNull
      @Override
      protected App<Mu<CircleSlashAttack<?>>, CircleSlashAttack<?>> buildCodec(Instance<CircleSlashAttack<?>> instance) {
         return this.attackDefault(instance, CircleSlashAttack::new);
      }
   }
}
