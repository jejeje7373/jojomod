package net.arna.jcraft.common.attack.moves.horus;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.projectile.LargeIcicleProjectile;
import net.arna.jcraft.common.entity.stand.HorusEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class StompAttack extends AbstractSimpleAttack<StompAttack, HorusEntity> {
   public StompAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<StompAttack> getMoveType() {
      return StompAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(HorusEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LargeIcicleProjectile icicle = new LargeIcicleProjectile(attacker.level(), user);
      attacker.setLastLargeIcicle(icicle);
      Direction gravity = GravityChangerAPI.getGravityDirection(user);
      Vec3 velocity = !attacker.isFree() && user.onGround()
         ? user.getLookAngle().add(RotationUtil.vecPlayerToWorld(new Vec3(0.0, 1.0, 0.0), gravity)).scale(0.01)
         : attacker.getLookAngle().add(RotationUtil.vecPlayerToWorld(new Vec3(0.0, -1.0, 0.0), gravity)).scale(0.01);
      double e = velocity.x;
      double f = velocity.y;
      double g = velocity.z;
      double l = velocity.horizontalDistance();
      icicle.moveTo(
         attacker.getX(),
         attacker.getY(),
         attacker.getZ(),
         (float)(Mth.atan2(-e, -g) * 57.2957763671875),
         (float)(Mth.atan2(f, l) * 57.2957763671875)
      );
      icicle.setDeltaMovement(velocity);
      icicle.lock();
      attacker.level().addFreshEntity(icicle);
      attacker.playSound((SoundEvent)JSoundRegistry.HORUS_STOMP_SLAM.get());
      return targets;
   }

   @NonNull
   protected StompAttack getThis() {
      return this;
   }

   @NonNull
   public StompAttack copy() {
      return this.copyExtras(
         new StompAttack(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<StompAttack> {
      public static final StompAttack.Type INSTANCE = new StompAttack.Type();

      @NonNull
      @Override
      protected App<Mu<StompAttack>, StompAttack> buildCodec(Instance<StompAttack> instance) {
         return this.attackDefault(instance, StompAttack::new);
      }
   }
}
