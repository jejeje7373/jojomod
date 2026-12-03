package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.AerobombProjectile;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.math.V3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class BombThrowAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<BombThrowAttack<A>, A> {
   public BombThrowAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      Vec3 forward = baseEntity.getLookAngle();
      Vec3 up = JUtils.getLocalUp(baseEntity);
      V3 location = new V3(baseEntity.position());
      V3 launchVel = new V3();
      location.add(forward, 2.5).add(up, 1.5);
      launchVel.add(forward, 0.2).add(up, 0.1).add(user.getDeltaMovement().scale(0.75));
      Level level = baseEntity.level();
      AerobombProjectile bomb = new AerobombProjectile(level);
      bomb.setPos(new Vec3(location.x, location.y, location.z));
      bomb.setDeltaMovement(new Vec3(launchVel.x, launchVel.y, launchVel.z));
      level.addFreshEntity(bomb);
      return Set.of();
   }

   @NonNull
   @Override
   public MoveType<BombThrowAttack<A>> getMoveType() {
      return BombThrowAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected BombThrowAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BombThrowAttack<A> copy() {
      return this.copyExtras(new BombThrowAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<BombThrowAttack<?>> {
      public static final BombThrowAttack.Type INSTANCE = new BombThrowAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BombThrowAttack<?>>, BombThrowAttack<?>> buildCodec(Instance<BombThrowAttack<?>> instance) {
         return this.baseDefault(instance).apply(instance, this.applyExtras(BombThrowAttack::new));
      }
   }
}
