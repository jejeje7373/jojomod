package net.arna.jcraft.common.attack.moves.horus;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.common.entity.projectile.IcicleProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class HorusBarrageAttack<A extends IAttacker<? extends A, ?>> extends AbstractBarrageAttack<HorusBarrageAttack<A>, A> {
   public HorusBarrageAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, int interval
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval);
      this.withHoldable();
   }

   @NotNull
   @Override
   public MoveType<HorusBarrageAttack<A>> getMoveType() {
      return HorusBarrageAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity baseEntity = attacker.getBaseEntity();
      IcicleProjectile icicle = new IcicleProjectile(baseEntity.level(), user);
      icicle.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 1.75F, 0.1F);
      Vec3 heightOffset = GravityChangerAPI.getEyeOffset(user).scale(0.75);
      icicle.setPos(
         baseEntity.position()
            .add(heightOffset)
            .add(baseEntity.getRandom().nextGaussian() / 3.0, baseEntity.getRandom().nextGaussian() / 3.0, baseEntity.getRandom().nextGaussian() / 3.0)
      );
      baseEntity.level().addFreshEntity(icicle);
      return targets;
   }

   @Override
   public void onUserMoveInput(A attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
      super.onUserMoveInput(attacker, type, pressed, moveInitiated);
      if (type.getMoveClass() == this.getMoveClass() && !pressed) {
         attacker.cancelMove();
      }
   }

   @NonNull
   protected HorusBarrageAttack<A> getThis() {
      return this;
   }

   @NonNull
   public HorusBarrageAttack<A> copy() {
      return this.copyExtras(
         new HorusBarrageAttack<>(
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

   public static class Type extends AbstractBarrageAttack.Type<HorusBarrageAttack<?>> {
      public static final HorusBarrageAttack.Type INSTANCE = new HorusBarrageAttack.Type();

      @NotNull
      @Override
      protected App<Mu<HorusBarrageAttack<?>>, HorusBarrageAttack<?>> buildCodec(Instance<HorusBarrageAttack<?>> instance) {
         return this.barrageDefault(instance, HorusBarrageAttack::new);
      }
   }
}
