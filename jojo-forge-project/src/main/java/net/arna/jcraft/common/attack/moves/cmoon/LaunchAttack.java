package net.arna.jcraft.common.attack.moves.cmoon;

import com.mojang.datafixers.Products.P12;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Function10;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.attack.core.data.AttackMoveExtras;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.entity.projectile.BlockProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

public final class LaunchAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<LaunchAttack<A>, A> {
   int numProjectiles;

   public LaunchAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, int projectiles
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.numProjectiles = projectiles;
      this.ranged = true;
      this.hitSpark = JParticleType.HIT_SPARK_2;
   }

   @NotNull
   public LaunchAttack<A> withProjectiles(int projectiles) {
      this.numProjectiles = projectiles;
      return this.getThis();
   }

   @NotNull
   @Override
   public MoveType<LaunchAttack<A>> getMoveType() {
      return LaunchAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity baseEntity = attacker.getBaseEntity();
      BlockState steppingState = baseEntity.getBlockStateOn();
      Direction gravity = GravityChangerAPI.getGravityDirection(user);
      Vector3f upDir = gravity.step().negate();
      Vec3 lookAngle = user.getLookAngle();

      for (int i = 0; i < this.numProjectiles; i++) {
         BlockProjectile block = new BlockProjectile(user);
         Vector3f launchDir = new Vector3f(upDir);
         if (this.numProjectiles > 1) {
            block.setTimeToLaunch(block.getTimeToLaunch() + 10 * (this.numProjectiles - i));
            launchDir.add((float)lookAngle.x * (float)i, (float)lookAngle.y * (float)i, (float)lookAngle.z * (float)i);
         }

         if (!steppingState.isAir() && steppingState.canOcclude()) {
            block.setBlockStack(steppingState.getBlock().asItem().getDefaultInstance());
         } else {
            block.setBlockStack(Items.STONE.getDefaultInstance());
         }

         block.moveTo(
            baseEntity.getX() + (double)launchDir.x * 1.5,
            baseEntity.getY() + (double)launchDir.y * 1.5,
            baseEntity.getZ() + (double)launchDir.z * 1.5,
            baseEntity.getYRot(),
            baseEntity.getXRot()
         );
         block.setDeltaMovement((double)launchDir.x * 0.4, (double)launchDir.y * 0.4, (double)launchDir.z * 0.4);
         baseEntity.level().addFreshEntity(block);
      }

      return targets;
   }

   @NonNull
   protected LaunchAttack<A> getThis() {
      return this;
   }

   @NonNull
   public LaunchAttack<A> copy() {
      return this.copyExtras(
         new LaunchAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.numProjectiles
         )
      );
   }

   public int getNumProjectiles() {
      return this.numProjectiles;
   }

   public static class Type extends AbstractSimpleAttack.Type<LaunchAttack<?>> {
      public static final LaunchAttack.Type INSTANCE = new LaunchAttack.Type();

      protected RecordCodecBuilder<LaunchAttack<?>, Integer> numProjectiles() {
         return Codec.INT.fieldOf("numProjectiles").forGetter(LaunchAttack::getNumProjectiles);
      }

      protected P12<Mu<LaunchAttack<?>>, BaseMoveExtras, AttackMoveExtras, Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, Integer> launchDefault(
         Instance<LaunchAttack<?>> instance
      ) {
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
            this.offset(),
            this.numProjectiles()
         );
      }

      protected App<Mu<LaunchAttack<?>>, LaunchAttack<?>> launchDefault(
         Instance<LaunchAttack<?>> instance,
         Function10<Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, Integer, LaunchAttack<?>> function
      ) {
         return this.launchDefault(instance).apply(instance, this.applyAttackExtras(function));
      }

      @NotNull
      @Override
      protected App<Mu<LaunchAttack<?>>, LaunchAttack<?>> buildCodec(Instance<LaunchAttack<?>> instance) {
         return this.launchDefault(instance, LaunchAttack::new);
      }
   }
}
