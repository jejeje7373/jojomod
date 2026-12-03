package net.arna.jcraft.common.attack.moves.purplehaze;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.PHCapsuleProjectile;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public class LaunchCapsuleAttack<A extends AbstractPurpleHazeEntity<? extends A, ?>> extends AbstractMove<LaunchCapsuleAttack<A>, A> {
   public LaunchCapsuleAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   public static void launchCapsule(AbstractPurpleHazeEntity<?, ?> attacker, LivingEntity user, Direction gravity, float speed, float yaw) {
      PHCapsuleProjectile capsule = new PHCapsuleProjectile(user, attacker.level(), attacker.getPoisonType());
      Vec2 corrected = RotationUtil.rotPlayerToWorld(yaw, user.getXRot(), gravity);
      JUtils.shoot(capsule, user, corrected.y, corrected.x, 0.0F, speed, 0.1F);
      Vec3 heightOffset = GravityChangerAPI.getEyeOffset(attacker.getUserOrThrow()).scale(0.5);
      capsule.setPos(attacker.getBaseEntity().position().add(heightOffset));
      attacker.level().addFreshEntity(capsule);
   }

   @NonNull
   @Override
   public MoveType<LaunchCapsuleAttack<A>> getMoveType() {
      return LaunchCapsuleAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity shooter = (LivingEntity)(attacker.isRemote() && !attacker.remoteControllable() ? attacker : user);
      launchCapsule(attacker, shooter, GravityChangerAPI.getGravityDirection(shooter), 0.8F, shooter.getYRot());
      return Set.of();
   }

   @NonNull
   protected LaunchCapsuleAttack<A> getThis() {
      return this;
   }

   @NonNull
   public LaunchCapsuleAttack<A> copy() {
      return this.copyExtras(new LaunchCapsuleAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<LaunchCapsuleAttack<?>> {
      public static final LaunchCapsuleAttack.Type INSTANCE = new LaunchCapsuleAttack.Type();

      @NonNull
      @Override
      protected App<Mu<LaunchCapsuleAttack<?>>, LaunchCapsuleAttack<?>> buildCodec(Instance<LaunchCapsuleAttack<?>> instance) {
         return this.baseDefault(instance, LaunchCapsuleAttack::new);
      }
   }
}
