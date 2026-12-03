package net.arna.jcraft.api.attack.moves;

import com.mojang.datafixers.Products.P13;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Function10;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.attack.core.data.AttackMoveExtras;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public abstract class AbstractBarrageAttack<T extends AbstractBarrageAttack<T, A>, A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<T, A> {
   private final int interval;
   protected boolean inflictsSlowness = true;
   private boolean stunWindsUp = true;
   private final int originalStun;

   protected AbstractBarrageAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, int interval
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.barrage = true;
      this.interval = interval;
      this.withBlockStun(3);
      this.withStunType(StunType.WINDED);
      this.withHitSpark(null);
      this.originalStun = stun;
   }

   @NonNull
   public T withoutSlowness() {
      this.inflictsSlowness = false;
      return this.getThis();
   }

   @Override
   public boolean shouldPerform(A attacker, int moveStun) {
      return attacker.hasUser() && this.hasWindupPassed(attacker, moveStun) && (this.getDuration() - this.getWindup() - moveStun) % this.interval == 0;
   }

   public T withNoStunWindup() {
      this.stunWindsUp = false;
      return this.getThis();
   }

   @Override
   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (this.stunWindsUp) {
         float twoThirdsDuration = 0.75F * (float)this.getDuration();
         if ((float)moveStun > twoThirdsDuration) {
            int newStun = (int)Mth.sqrt((float)this.originalStun / ((float)moveStun - twoThirdsDuration)) + this.originalStun / this.interval;
            this.withStun(newStun);
         } else {
            this.withStun(this.originalStun);
         }
      }

      if (attacker.hasUser() && this.inflictsSlowness && !attacker.isRemote()) {
         attacker.getUserOrThrow().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 2, true, false));
      }
   }

   @Override
   protected Set<LivingEntity> validateTargets(A attacker, Set<LivingEntity> targets) {
      if (attacker instanceof StandEntity<?, ?> stand) {
         for (LivingEntity target : targets) {
            StandEntity<?, ?> targetStand = JUtils.getStand(target);
            Vec3 forwardPos = stand.getLookAngle();
            forwardPos = new Vec3(stand.getX() + forwardPos.x, stand.getY() + forwardPos.y, stand.getZ() + forwardPos.z);
            if (targetStand != null
               && targetStand != attacker
               && targetStand.getCurrentMove() != null
               && targetStand.getCurrentMove().isBarrage()
               && !(targetStand.distanceToSqr(forwardPos) > 4.0)) {
               this.onClash(attacker.getUserOrThrow());
               this.onClash(target);
               if (target instanceof ServerPlayer serverPlayer) {
                  serverPlayer.connection.send(new ClientboundStopSoundPacket(null, SoundSource.PLAYERS));
               }

               if (attacker.getUserOrThrow() instanceof ServerPlayer serverPlayer) {
                  serverPlayer.connection.send(new ClientboundStopSoundPacket(null, SoundSource.PLAYERS));
               }

               stand.cancelMove();
               targetStand.cancelMove();
               Vec3 midPos = attacker.getBaseEntity().position().scale(0.5).add(targetStand.position().scale(0.5));
               attacker.getEntityWorld()
                  .playSound(null, midPos.x, midPos.y, midPos.z, (SoundEvent)JSoundRegistry.IMPACT_1.get(), SoundSource.NEUTRAL, 1.0F, 0.5F);
               return Set.of();
            }
         }

         return targets;
      } else {
         return targets;
      }
   }

   protected void onClash(LivingEntity entity) {
      entity.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
      entity.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.DAZED.get(), 10, 3, true, false));
   }

   @Override
   public int getBlow(A attacker) {
      int tick = this.getDuration() - attacker.getMoveStun();
      return tick <= this.getWindup() ? 0 : (tick - this.getWindup()) / this.getInterval();
   }

   @Override
   protected void createShockwaves(A attacker, LivingEntity user) {
      LivingEntity attackerEntity = attacker.getBaseEntity();
      RandomSource random = attackerEntity.getRandom();
      Vec3 shockwavePos = attackerEntity.position().add(random.nextGaussian() / 3.0, random.nextGaussian() / 3.0, random.nextGaussian() / 3.0);
      Vec3 rotVec = user.getLookAngle();
      shockwavePos = shockwavePos.add(rotVec);
      shockwavePos = shockwavePos.add(
         RotationUtil.vecPlayerToWorld(
            new Vec3(0.0, (double)attackerEntity.getBbHeight() / 1.8 - (double)this.getOffset(), 0.0), GravityChangerAPI.getGravityDirection(user)
         )
      );
      JComponentPlatformUtils.getShockwaveHandler(attacker.getEntityWorld()).addShockwave(shockwavePos, user.getLookAngle(), this.getDamage() / 1.5F);
   }

   @NonNull
   protected T copyExtras(@NonNull T base) {
      if (base == null) {
         throw new NullPointerException("base is marked non-null but is null");
      } else {
         AbstractBarrageAttack<T, A> cast = super.copyExtras(base);
         cast.inflictsSlowness = this.inflictsSlowness;
         return base;
      }
   }

   public int getInterval() {
      return this.interval;
   }

   public boolean isInflictsSlowness() {
      return this.inflictsSlowness;
   }

   public int getOriginalStun() {
      return this.originalStun;
   }

   public boolean isStunWindsUp() {
      return this.stunWindsUp;
   }

   protected abstract static class Type<M extends AbstractBarrageAttack<? extends M, ?>> extends AbstractSimpleAttack.Type<M> {
      protected RecordCodecBuilder<M, Integer> interval() {
         return Codec.INT.fieldOf("interval").forGetter(AbstractBarrageAttack::getInterval);
      }

      protected RecordCodecBuilder<M, Boolean> inflictsSlowness() {
         return Codec.BOOL.optionalFieldOf("inflicts_slowness", true).forGetter(AbstractBarrageAttack::isInflictsSlowness);
      }

      protected P13<Mu<M>, BaseMoveExtras, AttackMoveExtras, Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, Integer, Boolean> barrageDefault(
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
            this.hitboxSize(),
            this.knockback(),
            this.offset(),
            this.interval(),
            this.inflictsSlowness()
         );
      }

      protected App<Mu<M>, M> barrageDefault(
         Instance<M> instance, Function10<Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, Integer, M> function
      ) {
         return this.barrageDefault(instance)
            .apply(
               instance,
               this.applyAttackExtras((cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval, inflictsSlowness) -> {
                  M move = (M)function.apply(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval);
                  if (!inflictsSlowness) {
                     move.withoutSlowness();
                  }

                  return move;
               })
            );
      }
   }
}
