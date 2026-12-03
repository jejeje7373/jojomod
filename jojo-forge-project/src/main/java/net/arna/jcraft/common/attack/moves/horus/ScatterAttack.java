package net.arna.jcraft.common.attack.moves.horus;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.IcicleProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class ScatterAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<ScatterAttack<A>, A> {
   public ScatterAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<ScatterAttack<A>> getMoveType() {
      return ScatterAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      for (int batch = 0; batch < 2; batch++) {
         float offset = batch == 0 ? 10.0F : -10.0F;

         for (int i = 1; i < 4; i++) {
            IcicleProjectile icicle = new IcicleProjectile(attacker.getBaseEntity().level(), user);
            float pitch = user.getXRot();
            float yaw = user.getYRot() + (float)i * offset;
            Vec3 rotVec = RotationUtil.vecPlayerToWorld(RotationUtil.rotToVec(yaw, pitch), GravityChangerAPI.getGravityDirection(user));
            icicle.shoot(rotVec.x, rotVec.y, rotVec.z, 1.75F, 0.1F);
            Vec3 upVec = GravityChangerAPI.getEyeOffset(attacker.getUserOrThrow());
            Vec3 heightOffset = upVec.scale(0.75);
            icicle.setPos(attacker.getBaseEntity().position().add(heightOffset));
            icicle.withReflect();
            attacker.getBaseEntity().level().addFreshEntity(icicle);
         }
      }

      return Set.of();
   }

   @NonNull
   protected ScatterAttack<A> getThis() {
      return this;
   }

   @NonNull
   public ScatterAttack<A> copy() {
      return this.copyExtras(new ScatterAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<ScatterAttack<?>> {
      public static final ScatterAttack.Type INSTANCE = new ScatterAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ScatterAttack<?>>, ScatterAttack<?>> buildCodec(Instance<ScatterAttack<?>> instance) {
         return this.baseDefault(instance, ScatterAttack::new);
      }
   }
}
