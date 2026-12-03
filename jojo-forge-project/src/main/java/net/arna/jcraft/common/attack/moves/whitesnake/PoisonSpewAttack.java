package net.arna.jcraft.common.attack.moves.whitesnake;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.projectile.WSAcidProjectile;
import net.minecraft.world.entity.LivingEntity;

public final class PoisonSpewAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<PoisonSpewAttack<A>, A> {
   public PoisonSpewAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<PoisonSpewAttack<A>> getMoveType() {
      return PoisonSpewAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      WSAcidProjectile acidProjectile = new WSAcidProjectile(baseEntity.level(), user);
      acidProjectile.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 1.33F, 0.0F);
      acidProjectile.setPos(baseEntity.getEyePosition());
      baseEntity.level().addFreshEntity(acidProjectile);
      return super.perform(attacker, user);
   }

   @NonNull
   protected PoisonSpewAttack<A> getThis() {
      return this;
   }

   @NonNull
   public PoisonSpewAttack<A> copy() {
      return this.copyExtras(
         new PoisonSpewAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<PoisonSpewAttack<?>> {
      public static final PoisonSpewAttack.Type INSTANCE = new PoisonSpewAttack.Type();

      @NonNull
      @Override
      protected App<Mu<PoisonSpewAttack<?>>, PoisonSpewAttack<?>> buildCodec(Instance<PoisonSpewAttack<?>> instance) {
         return this.attackDefault(instance, PoisonSpewAttack::new);
      }
   }
}
