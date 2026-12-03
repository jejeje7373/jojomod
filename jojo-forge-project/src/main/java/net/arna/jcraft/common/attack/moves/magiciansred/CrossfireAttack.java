package net.arna.jcraft.common.attack.moves.magiciansred;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.AnkhProjectile;
import net.minecraft.world.entity.LivingEntity;

public final class CrossfireAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<CrossfireAttack<A>, A> {
   public CrossfireAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<CrossfireAttack<A>> getMoveType() {
      return CrossfireAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();

      for (int i = 0; i < 3; i++) {
         AnkhProjectile ankh = new AnkhProjectile(baseEntity.level(), user);
         ankh.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 1.0F, 5.0F);
         ankh.setPos(this.getOffsetHeightPos(attacker));
         baseEntity.level().addFreshEntity(ankh);
      }

      return Set.of();
   }

   @NonNull
   protected CrossfireAttack<A> getThis() {
      return this;
   }

   @NonNull
   public CrossfireAttack<A> copy() {
      return this.copyExtras(new CrossfireAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<CrossfireAttack<?>> {
      public static final CrossfireAttack.Type INSTANCE = new CrossfireAttack.Type();

      @NonNull
      @Override
      protected App<Mu<CrossfireAttack<?>>, CrossfireAttack<?>> buildCodec(Instance<CrossfireAttack<?>> instance) {
         return this.baseDefault(instance, CrossfireAttack::new);
      }
   }
}
