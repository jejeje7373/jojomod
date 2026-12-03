package net.arna.jcraft.common.attack.moves.kingcrimson;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.BloodProjectile;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;

public final class BloodThrowAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<BloodThrowAttack<A>, A> {
   public BloodThrowAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<BloodThrowAttack<A>> getMoveType() {
      return BloodThrowAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      LivingEntity baseEntity = attacker.getBaseEntity();
      attacker.getUserOrThrow().hurt(baseEntity.level().damageSources().magic(), 0.1F);
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      BloodProjectile bloodProjectile = new BloodProjectile(baseEntity.level(), user);
      bloodProjectile.pickup = Pickup.CREATIVE_ONLY;
      bloodProjectile.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, user.isShiftKeyDown() ? 1.33F : 0.66F, 0.0F);
      bloodProjectile.setPos(baseEntity.getEyePosition());
      baseEntity.level().addFreshEntity(bloodProjectile);
      return Set.of();
   }

   @NonNull
   protected BloodThrowAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BloodThrowAttack<A> copy() {
      return this.copyExtras(new BloodThrowAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<BloodThrowAttack<?>> {
      public static final BloodThrowAttack.Type INSTANCE = new BloodThrowAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BloodThrowAttack<?>>, BloodThrowAttack<?>> buildCodec(Instance<BloodThrowAttack<?>> instance) {
         return this.baseDefault(instance, BloodThrowAttack::new);
      }
   }
}
