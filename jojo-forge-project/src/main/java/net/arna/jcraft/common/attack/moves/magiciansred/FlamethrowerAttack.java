package net.arna.jcraft.common.attack.moves.magiciansred;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.api.splatter.JSplatterManager;
import net.arna.jcraft.common.splatter.GasolineSplatter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class FlamethrowerAttack<A extends IAttacker<? extends A, ?>> extends AbstractBarrageAttack<FlamethrowerAttack<A>, A> {
   public FlamethrowerAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, int interval
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval);
   }

   @NonNull
   @Override
   public MoveType<FlamethrowerAttack<A>> getMoveType() {
      return FlamethrowerAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);

      for (LivingEntity target : targets) {
         if (!target.isOnFire()) {
            target.setSecondsOnFire(this.getInterval());
         }
      }

      return targets;
   }

   @Override
   protected void performHook(A attacker, Set<LivingEntity> targets, Set<AABB> boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      if (!baseEntity.level().isClientSide()) {
         JSplatterManager splatterManager = JSplatterManager.get(baseEntity.level());

         for (AABB box : boxes) {
            splatterManager.getIntersections(box, s -> s instanceof GasolineSplatter).forEach(s -> ((GasolineSplatter)s).lightOnFire());
         }
      }
   }

   @NonNull
   protected FlamethrowerAttack<A> getThis() {
      return this;
   }

   @NonNull
   public FlamethrowerAttack<A> copy() {
      return this.copyExtras(
         new FlamethrowerAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getInterval()
         )
      );
   }

   public static class Type extends AbstractBarrageAttack.Type<FlamethrowerAttack<?>> {
      public static final FlamethrowerAttack.Type INSTANCE = new FlamethrowerAttack.Type();

      @NonNull
      @Override
      protected App<Mu<FlamethrowerAttack<?>>, FlamethrowerAttack<?>> buildCodec(Instance<FlamethrowerAttack<?>> instance) {
         return this.barrageDefault(instance, FlamethrowerAttack::new);
      }
   }
}
