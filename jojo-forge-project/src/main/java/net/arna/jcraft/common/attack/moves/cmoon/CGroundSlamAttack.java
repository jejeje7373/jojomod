package net.arna.jcraft.common.attack.moves.cmoon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

public final class CGroundSlamAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<CGroundSlamAttack<A>, A> {
   public CGroundSlamAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      LivingEntity user = attacker.getUserOrThrow();
      Vector3f launchVel = GravityChangerAPI.getGravityDirection(user).step();
      if (user.isShiftKeyDown()) {
         launchVel.negate();
      }

      GravityChangerAPI.setWorldVelocity(target, launchVel);
      target.hurtMarked = true;
   }

   @Override
   public void performHook(A attacker, Set<LivingEntity> targets, Set<AABB> boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      Level world = baseEntity.level();
      Vec3i gravityVector = GravityChangerAPI.getGravityDirection(baseEntity).getNormal();
      LivingEntity user = attacker.getUserOrThrow();
      if (mayBreak(user, null)) {
         BlockPos bPos = baseEntity.blockPosition();
         Vec3i min = new Vec3i(-2, -2, -2);
         Vec3i max = new Vec3i(3, 3, 3);
         min = min.subtract(gravityVector);
         max = max.offset(gravityVector);

         for (int x = min.getX(); x < max.getX(); x++) {
            for (int y = min.getY(); y < max.getY(); y++) {
               for (int z = min.getZ(); z < max.getZ(); z++) {
                  BlockPos curPos = bPos.offset(x, y, z);
                  if (mayBreak(user, curPos, s -> s.getBlock().getExplosionResistance() <= 10.0F && !s.isAir())) {
                     BlockState curState = world.getBlockState(curPos);
                     FallingBlockEntity fallingBlock = FallingBlockEntity.fall(world, curPos, curState);
                     fallingBlock.setDeltaMovement(
                        (double)(-gravityVector.getX()) * 0.5, (double)(-gravityVector.getY()) * 0.5, (double)(-gravityVector.getZ()) * 0.5
                     );
                     fallingBlock.time = -120;
                     fallingBlock.hurtMarked = true;
                     fallingBlock.hasImpulse = true;
                  }
               }
            }
         }
      }

      Vec3 shockwavePos = baseEntity.position().add(rotationVector);
      Vec3 shockwaveRotation = new Vec3(GravityChangerAPI.getGravityDirection(baseEntity).step());
      JComponentPlatformUtils.getShockwaveHandler(baseEntity.level()).addShockwave(shockwavePos, shockwaveRotation, 4.0F);
   }

   @NotNull
   @Override
   public MoveType<CGroundSlamAttack<A>> getMoveType() {
      return CGroundSlamAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected CGroundSlamAttack<A> getThis() {
      return this;
   }

   @NonNull
   public CGroundSlamAttack<A> copy() {
      return this.copyExtras(
         new CGroundSlamAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<CGroundSlamAttack<?>> {
      public static final CGroundSlamAttack.Type INSTANCE = new CGroundSlamAttack.Type();

      @NotNull
      @Override
      protected App<Mu<CGroundSlamAttack<?>>, CGroundSlamAttack<?>> buildCodec(Instance<CGroundSlamAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset()
            )
            .apply(instance, this.applyAttackExtras(CGroundSlamAttack::new));
      }
   }
}
