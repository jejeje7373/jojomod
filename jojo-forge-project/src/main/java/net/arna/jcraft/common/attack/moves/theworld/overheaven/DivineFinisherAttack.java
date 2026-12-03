package net.arna.jcraft.common.attack.moves.theworld.overheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.phys.Vec3;

public final class DivineFinisherAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<DivineFinisherAttack<A>, A> {
   public DivineFinisherAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<DivineFinisherAttack<A>> getMoveType() {
      return DivineFinisherAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity baseEntity = attacker.getBaseEntity();
      Vec3 rotVec = user.getLookAngle();

      for (int i = 0; i < 4; i++) {
         KnifeProjectile knife = new KnifeProjectile(baseEntity.level(), user);
         knife.setDelayedLightning(10 + i * 5);
         knife.pickup = Pickup.CREATIVE_ONLY;
         knife.setNoGravity(true);
         knife.setDeltaMovement(new Vec3(rotVec.x * 0.7, 0.0, rotVec.z * 0.7).yRot(1.5708F * (float)i));
         knife.setPos(baseEntity.getEyePosition());
         baseEntity.level().addFreshEntity(knife);
      }

      return targets;
   }

   @NonNull
   protected DivineFinisherAttack<A> getThis() {
      return this;
   }

   @NonNull
   public DivineFinisherAttack<A> copy() {
      return this.copyExtras(
         new DivineFinisherAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<DivineFinisherAttack<?>> {
      public static final DivineFinisherAttack.Type INSTANCE = new DivineFinisherAttack.Type();

      @NonNull
      @Override
      protected App<Mu<DivineFinisherAttack<?>>, DivineFinisherAttack<?>> buildCodec(Instance<DivineFinisherAttack<?>> instance) {
         return this.attackDefault(instance, DivineFinisherAttack::new);
      }
   }
}
