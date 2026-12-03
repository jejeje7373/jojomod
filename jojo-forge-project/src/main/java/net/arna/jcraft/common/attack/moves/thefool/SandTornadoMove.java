package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.SandTornadoEntity;
import net.minecraft.world.entity.LivingEntity;

public final class SandTornadoMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<SandTornadoMove<A>, A> {
   public SandTornadoMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<SandTornadoMove<A>> getMoveType() {
      return SandTornadoMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      SandTornadoEntity sandTornado = new SandTornadoEntity(baseEntity.level());
      sandTornado.setMaster(user);
      sandTornado.moveTo(baseEntity.getX(), baseEntity.getY() + 1.5, baseEntity.getZ(), baseEntity.getYRot(), baseEntity.getXRot());
      baseEntity.level().addFreshEntity(sandTornado);
      return Set.of();
   }

   @NonNull
   protected SandTornadoMove<A> getThis() {
      return this;
   }

   @NonNull
   public SandTornadoMove<A> copy() {
      return this.copyExtras(new SandTornadoMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<SandTornadoMove<?>> {
      public static final SandTornadoMove.Type INSTANCE = new SandTornadoMove.Type();

      @NonNull
      @Override
      protected App<Mu<SandTornadoMove<?>>, SandTornadoMove<?>> buildCodec(Instance<SandTornadoMove<?>> instance) {
         return this.baseDefault(instance, SandTornadoMove::new);
      }
   }
}
