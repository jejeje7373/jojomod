package net.arna.jcraft.common.attack.moves.horus;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.IceBranchProjectile;
import net.minecraft.world.entity.LivingEntity;

public class ChasingFreezeAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<ChasingFreezeAttack<A>, A> {
   public ChasingFreezeAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<ChasingFreezeAttack<A>> getMoveType() {
      return ChasingFreezeAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      IceBranchProjectile iceBranchProjectile = new IceBranchProjectile(baseEntity.level(), user, 0);
      iceBranchProjectile.moveTo(
         baseEntity.getX(), baseEntity.getY(), baseEntity.getZ(), -baseEntity.getYRot() + 180.0F, -baseEntity.getXRot()
      );
      baseEntity.level().addFreshEntity(iceBranchProjectile);
      return Set.of();
   }

   @NonNull
   protected ChasingFreezeAttack<A> getThis() {
      return this;
   }

   @NonNull
   public ChasingFreezeAttack<A> copy() {
      return this.copyExtras(new ChasingFreezeAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<ChasingFreezeAttack<?>> {
      public static final ChasingFreezeAttack.Type INSTANCE = new ChasingFreezeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ChasingFreezeAttack<?>>, ChasingFreezeAttack<?>> buildCodec(Instance<ChasingFreezeAttack<?>> instance) {
         return this.baseDefault(instance, ChasingFreezeAttack::new);
      }
   }
}
