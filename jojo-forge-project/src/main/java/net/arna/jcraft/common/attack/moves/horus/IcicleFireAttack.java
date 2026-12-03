package net.arna.jcraft.common.attack.moves.horus;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.LargeIcicleProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class IcicleFireAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<IcicleFireAttack<A>, A> {
   public static int MAX_ICICLE_CHARGE_TIME = 30;

   public IcicleFireAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<IcicleFireAttack<A>> getMoveType() {
      return IcicleFireAttack.Type.INSTANCE.cast();
   }

   @Override
   public boolean shouldPerform(A attacker, int moveStun) {
      return super.shouldPerform(attacker, moveStun);
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      LargeIcicleProjectile instantIcicle = new LargeIcicleProjectile(baseEntity.level(), user);
      float scale = Mth.clamp((float)this.getChargeTime() / ((float)MAX_ICICLE_CHARGE_TIME - 2.0F), 0.1F, 1.0F);
      instantIcicle.setScale(scale);
      instantIcicle.setInstant(true);
      Vec3 heightOffset = GravityChangerAPI.getEyeOffset(user).scale(0.75);
      Vec3 velocity = user.getLookAngle().scale(0.01);
      double e = velocity.x;
      double f = velocity.y;
      double g = velocity.z;
      double l = velocity.horizontalDistance();
      instantIcicle.moveTo(
         baseEntity.getX() + heightOffset.x,
         baseEntity.getY() + heightOffset.y,
         baseEntity.getZ() + heightOffset.z,
         (float)(Mth.atan2(-e, -g) * 57.2957763671875),
         (float)(Mth.atan2(f, l) * 57.2957763671875)
      );
      instantIcicle.setDeltaMovement(velocity);
      instantIcicle.lock();
      baseEntity.level().addFreshEntity(instantIcicle);
      return Set.of();
   }

   @NonNull
   protected IcicleFireAttack<A> getThis() {
      return this;
   }

   @NonNull
   public IcicleFireAttack<A> copy() {
      return this.copyExtras(new IcicleFireAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<IcicleFireAttack<?>> {
      public static final IcicleFireAttack.Type INSTANCE = new IcicleFireAttack.Type();

      @NonNull
      @Override
      protected App<Mu<IcicleFireAttack<?>>, IcicleFireAttack<?>> buildCodec(Instance<IcicleFireAttack<?>> instance) {
         return this.baseDefault(instance, IcicleFireAttack::new);
      }
   }
}
