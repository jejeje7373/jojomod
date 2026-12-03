package net.arna.jcraft.api.attack.moves;

import com.mojang.datafixers.Products.P13;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Function9;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.misc.JBlockBreaker;
import net.arna.jcraft.common.attack.core.data.AttackMoveExtras;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public abstract class AbstractHitscanAttack<T extends AbstractHitscanAttack<T, A>, A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<T, A> {
   protected float range;
   protected float spread;
   protected boolean cancelMoves = true;
   @NonNull
   protected JParticleType shootSpark = JParticleType.LEMON;

   protected AbstractHitscanAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float knockback, float range, float spread
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, 0.0F, knockback, 0.0F);
      this.range = range;
      this.spread = spread;
   }

   public T withRange(float range) {
      this.range = range;
      return this.getThis();
   }

   public T withSpread(float spread) {
      this.spread = spread;
      return this.getThis();
   }

   public T withCancelMoves(boolean cancel) {
      this.cancelMoves = cancel;
      return this.getThis();
   }

   public T withShootSpark(JParticleType shootSpark) {
      this.shootSpark = shootSpark;
      return this.getThis();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      if (user != null) {
         this.fire(attacker, user, user.position().add(GravityChangerAPI.getEyeOffset(user)), user.getLookAngle());
      }

      return Set.of();
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      Attacks.damageLogic(
         attacker.getEntityWorld(),
         target,
         new AttackData(
            kbVec,
            this.getStun(),
            this.getStunType().ordinal(),
            this.isOverrideStun(),
            this.getDamage(),
            this.isLift(),
            this.getBlockStun(),
            damageSource,
            attacker.getUserOrThrow(),
            this.getHitAnimation(),
            attacker.getMoveUsage(),
            this.isCanBackstab(),
            this.getBlockableType().isNonBlockable(),
            this.cancelMoves
         )
      );
   }

   public Vec3 fire(A attacker, LivingEntity user, Vec3 start, Vec3 direction) {
      RandomSource random = user.getRandom();
      LivingEntity base = attacker.getBaseEntity();
      HitResult goal = JUtils.raycastAll(
         attacker.isRemote() ? base : user,
         start,
         start.add(direction.scale((double)this.getRange())),
         Fluid.NONE,
         EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(EntitySelector.NO_SPECTATORS)
      );
      Vec3 rawGoalLocation = goal.getLocation();
      Vec3 goalLocation = rawGoalLocation.add(direction);
      Vec3 attackerEyePos = base.position().add(GravityChangerAPI.getEyeOffset(base));
      Vec3 attackVector = goalLocation.subtract(attackerEyePos)
         .xRot((float)random.nextGaussian() * this.getSpread())
         .yRot((float)random.nextGaussian() * this.getSpread())
         .zRot((float)random.nextGaussian() * this.getSpread());
      HitResult hitResult = JUtils.raycastAll(
         base, attackerEyePos, attackerEyePos.add(attackVector), Fluid.ANY, EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(EntitySelector.NO_SPECTATORS)
      );
      Vec3 hitPos = hitResult.getLocation();
      if (hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) {
         if (((EntityHitResult)hitResult).getEntity() instanceof LivingEntity living) {
            Vec3 kbVec = direction.scale((double)this.getKnockback()).add(new Vec3(0.0, (double)(Math.abs(this.getKnockback()) / 4.0F), 0.0));
            this.processTarget(attacker, living, kbVec, attacker.getDamageSource());
         }
      } else if (hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && user.level().getGameRules().getBoolean(JCraft.STAND_GRIEFING)) {
         BlockPos pos = ((BlockHitResult)hitResult).getBlockPos();
         BlockState state = user.level().getBlockState(pos);
         if (state.getFluidState().isEmpty() && mayBreak(user, pos)) {
            AABB box = AABB.ofSize(hitResult.getLocation(), 1.0, 1.0, 1.0);
            Level level = attacker.getEntityWorld();
            float breakage = this.getBreakage(attacker, level, pos, box);
            JBlockBreaker.setBreakState(level, user, pos, breakage);
         }
      }

      if (hitResult.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
         JCraft.createParticle(
            (ServerLevel)user.level(),
            hitResult.getLocation().x() + random.nextGaussian() * 0.25,
            hitResult.getLocation().y() + random.nextGaussian() * 0.25,
            hitResult.getLocation().z() + random.nextGaussian() * 0.25,
            this.hitSpark
         );
      }

      JCraft.createHitscanTraceParticle(
         (ServerLevel)user.level(), this.hitscanTraceParticleOrigin(attacker), this.hitscanTraceParticleVelocity(attacker, hitPos), this.shootSpark
      );
      return hitPos;
   }

   protected Vec3 hitscanTraceParticleOrigin(A attacker) {
      return attacker.getBaseEntity().getEyePosition();
   }

   protected Vec3 hitscanTraceParticleVelocity(A attacker, Vec3 goal) {
      return goal.subtract(attacker.getBaseEntity().getEyePosition());
   }

   @NonNull
   protected T copyExtras(@NonNull T base) {
      if (base == null) {
         throw new NullPointerException("base is marked non-null but is null");
      } else {
         T copy = super.copyExtras(base);
         copy.withShootSpark(this.shootSpark);
         return copy;
      }
   }

   public float getRange() {
      return this.range;
   }

   public float getSpread() {
      return this.spread;
   }

   @NonNull
   public JParticleType getShootSpark() {
      return this.shootSpark;
   }

   public boolean isCancelMoves() {
      return this.cancelMoves;
   }

   protected abstract static class Type<M extends AbstractHitscanAttack<? extends M, ?>> extends AbstractSimpleAttack.Type<M> {
      protected RecordCodecBuilder<M, Float> range() {
         return Codec.FLOAT.fieldOf("range").forGetter(AbstractHitscanAttack::getRange);
      }

      protected RecordCodecBuilder<M, Float> spread() {
         return Codec.FLOAT.fieldOf("spread").forGetter(AbstractHitscanAttack::getSpread);
      }

      protected RecordCodecBuilder<M, JParticleType> shootSpark() {
         return JParticleType.CODEC.optionalFieldOf("shootSpark", JParticleType.FLASH).forGetter(AbstractHitscanAttack::getShootSpark);
      }

      protected RecordCodecBuilder<M, Boolean> cancelMoves() {
         return Codec.BOOL.fieldOf("cancelMoves").forGetter(AbstractHitscanAttack::isCancelMoves);
      }

      protected P13<Mu<M>, BaseMoveExtras, AttackMoveExtras, Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, JParticleType, Boolean> hitscanDefault(
         Instance<M> instance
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
            this.knockback(),
            this.range(),
            this.spread(),
            this.shootSpark(),
            this.cancelMoves()
         );
      }

      protected App<Mu<M>, M> hitscanDefault(Instance<M> instance, Function9<Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, M> function) {
         return this.hitscanDefault(instance)
            .apply(
               instance,
               this.applyAttackExtras((cooldown, windup, duration, moveDistance, damage, stun, knockback, range, spread, shootSpark, cancelMoves) -> {
                  M move = (M)function.apply(cooldown, windup, duration, moveDistance, damage, stun, knockback, range, spread);
                  move.withShootSpark(shootSpark);
                  move.withCancelMoves(cancelMoves);
                  return move;
               })
            );
      }
   }
}
