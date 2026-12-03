package net.arna.jcraft.common.attack.moves.vampire;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.projectile.LaserProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class SpaceRipperAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<SpaceRipperAttack<A>, A> {
   public SpaceRipperAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<SpaceRipperAttack<A>> getMoveType() {
      return SpaceRipperAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Vec3 rotVec = user.getLookAngle();
      int chargeTime = this.getChargeTime();

      for (int i = -1; i < 3; i += 2) {
         LaserProjectile laser = new LaserProjectile(attacker.getEntityWorld(), user);
         laser.setDeltaMovement(attacker.getBaseEntity().getLookAngle().scale(2.0 + (double)(chargeTime - 15) / 10.0));
         Vec3 sideOffset = rotVec.yRot(1.5707964F * (float)i).scale(0.125);
         Vec3 offset = RotationUtil.vecPlayerToWorld(
            sideOffset.x, sideOffset.y + (double)user.getEyeHeight(), sideOffset.z, GravityChangerAPI.getGravityDirection(user)
         );
         Vec3 offsetHeightPos = attacker.getBaseEntity().position().add(offset);
         laser.setPos(offsetHeightPos);
         if (chargeTime > 24) {
            laser.setUnblockable(true);
         }

         attacker.getEntityWorld().addFreshEntity(laser);
         JComponentPlatformUtils.getShockwaveHandler(user.level()).addShockwave(offsetHeightPos, rotVec, 2.0F);
      }

      JUtils.serverPlaySound((SoundEvent)JSoundRegistry.VAMPIRE_LASER_FIRE.get(), (ServerLevel)user.level(), user.position(), 96.0);
      return Set.of();
   }

   @NonNull
   protected SpaceRipperAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SpaceRipperAttack<A> copy() {
      return this.copyExtras(new SpaceRipperAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<SpaceRipperAttack<?>> {
      public static final SpaceRipperAttack.Type INSTANCE = new SpaceRipperAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SpaceRipperAttack<?>>, SpaceRipperAttack<?>> buildCodec(Instance<SpaceRipperAttack<?>> instance) {
         return this.baseDefault(instance, SpaceRipperAttack::new);
      }
   }
}
