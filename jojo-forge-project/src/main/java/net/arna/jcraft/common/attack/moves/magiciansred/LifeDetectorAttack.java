package net.arna.jcraft.common.attack.moves.magiciansred;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.LifeDetectorEntity;
import net.minecraft.world.entity.LivingEntity;

public final class LifeDetectorAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<LifeDetectorAttack<A>, A> {
   public LifeDetectorAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<LifeDetectorAttack<A>> getMoveType() {
      return LifeDetectorAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      LifeDetectorEntity lifeDetector = new LifeDetectorEntity(baseEntity.level());
      lifeDetector.setMaster(user);
      lifeDetector.moveTo(baseEntity.getX(), baseEntity.getY() + 1.5, baseEntity.getZ(), baseEntity.getYRot(), baseEntity.getXRot());
      baseEntity.level().addFreshEntity(lifeDetector);
      return Set.of();
   }

   @NonNull
   protected LifeDetectorAttack<A> getThis() {
      return this;
   }

   @NonNull
   public LifeDetectorAttack<A> copy() {
      return this.copyExtras(new LifeDetectorAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<LifeDetectorAttack<?>> {
      public static final LifeDetectorAttack.Type INSTANCE = new LifeDetectorAttack.Type();

      @NonNull
      @Override
      protected App<Mu<LifeDetectorAttack<?>>, LifeDetectorAttack<?>> buildCodec(Instance<LifeDetectorAttack<?>> instance) {
         return this.baseDefault(instance, LifeDetectorAttack::new);
      }
   }
}
