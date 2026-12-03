package net.arna.jcraft.common.attack.moves.theworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.attack.core.itfs.AttackRotationOffsetOverride;
import net.arna.jcraft.common.attack.moves.shared.CounterMissMove;
import net.arna.jcraft.common.entity.stand.TheWorldEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class FeignBarrageCounterAttack extends AbstractCounterAttack<FeignBarrageCounterAttack, TheWorldEntity> implements AttackRotationOffsetOverride {
   private static final CounterMissMove<TheWorldEntity> missAttack = new CounterMissMove<>(10);
   private final AbstractMove<?, ? super TheWorldEntity> hitMove;

   public FeignBarrageCounterAttack(int cooldown, int windup, int duration, float moveDistance, AbstractMove<?, ? super TheWorldEntity> hitMove) {
      super(cooldown, windup, duration, moveDistance);
      this.hitMove = hitMove;
   }

   public void whiff(@NonNull TheWorldEntity attacker, @NonNull LivingEntity user) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         attacker.setMove(missAttack, TheWorldEntity.State.COUNTER_MISS);
         JCraft.stun(user, missAttack.getDuration(), 0);
      }
   }

   public void counter(@NonNull TheWorldEntity attacker, Entity countered, DamageSource counteredDamageSource) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else {
         super.counter(attacker, countered, counteredDamageSource);
         if (countered != null && attacker.hasUser()) {
            LivingEntity user = attacker.getUserOrThrow();
            Vec3 behind = countered.position().subtract(countered.getLookAngle());
            BlockPos behindBlockPos = new BlockPos((int)behind.x, (int)behind.y, (int)behind.z);
            JUtils.setVelocity(user, 0.0, 0.0, 0.0);
            if (!user.level().getBlockState(behindBlockPos).canOcclude()) {
               user.teleportToWithTicket(behind.x, behind.y, behind.z);
            }

            user.lookAt(Anchor.EYES, countered.getEyePosition());
            if (countered instanceof LivingEntity livingEntity) {
               livingEntity.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
               JCraft.stun(livingEntity, 20, 0);
               JUtils.cancelMoves(livingEntity);
            }

            attacker.setMove(this.hitMove, TheWorldEntity.State.COUNTER_HIT);
            attacker.playSound((SoundEvent)JSoundRegistry.TIME_SKIP.get(), 1.0F, 1.0F);
         }
      }
   }

   @NonNull
   @Override
   public MoveType<FeignBarrageCounterAttack> getMoveType() {
      return FeignBarrageCounterAttack.Type.INSTANCE;
   }

   @NonNull
   protected FeignBarrageCounterAttack getThis() {
      return this;
   }

   @NonNull
   public FeignBarrageCounterAttack copy() {
      return this.copyExtras(new FeignBarrageCounterAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.hitMove));
   }

   @Override
   public float getAttackRotationOffset(StandEntity<?, ?> attacker) {
      return attacker.getMoveStun() > this.getWindupPoint() ? attacker.getStandData().getIdleRotation() : 90.0F;
   }

   public AbstractMove<?, ? super TheWorldEntity> getHitMove() {
      return this.hitMove;
   }

   public static class Type extends AbstractMove.Type<FeignBarrageCounterAttack> {
      public static final FeignBarrageCounterAttack.Type INSTANCE = new FeignBarrageCounterAttack.Type();

      @NonNull
      @Override
      protected App<Mu<FeignBarrageCounterAttack>, FeignBarrageCounterAttack> buildCodec(Instance<FeignBarrageCounterAttack> instance) {
         return this.baseDefault(instance)
            .and(
               JRegistries.MOVE_CODEC
                  .fieldOf("hit_move")
                  .<AbstractMove<?, ? super TheWorldEntity>>xmap(m -> (AbstractMove<?, ? super TheWorldEntity>)m, m -> (AbstractMove<?, ?>)m)
                  .forGetter(FeignBarrageCounterAttack::getHitMove)
            )
            .apply(instance, this.applyExtras(FeignBarrageCounterAttack::new));
      }
   }
}
