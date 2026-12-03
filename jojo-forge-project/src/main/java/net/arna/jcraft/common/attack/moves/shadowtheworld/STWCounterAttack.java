package net.arna.jcraft.common.attack.moves.shadowtheworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.attack.moves.shared.CounterMissMove;
import net.arna.jcraft.common.entity.stand.ShadowTheWorldEntity;
import net.arna.jcraft.common.network.s2c.PlayerAnimPacket;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class STWCounterAttack<A extends StandEntity<? extends A, ?>> extends AbstractCounterAttack<STWCounterAttack<A>, A> {
   private static final CounterMissMove<ShadowTheWorldEntity> missAttack = new CounterMissMove<>(20);

   public STWCounterAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<STWCounterAttack<A>> getMoveType() {
      return STWCounterAttack.Type.INSTANCE.cast();
   }

   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      LivingEntity user = attacker.getUserOrThrow();
      if (user instanceof ServerPlayer player) {
         JSpec<?, ?> spec = JComponentPlatformUtils.getSpecData(player).getSpec();
         if (spec != null) {
            spec.cancelMove();
         }

         JUtils.around((ServerLevel)player.level(), player.position(), 96.0).forEach(serverPlayer -> PlayerAnimPacket.send(player, serverPlayer, "stw.cntr"));
      }

      JCraft.stun(user, 20, 0);
   }

   public void whiff(@NonNull A attacker, @NonNull LivingEntity user) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         attacker.cancelMove();
         attacker.desummon(false);
         JCraft.stun(user, missAttack.getDuration(), 0);
      }
   }

   public void counter(@NonNull A attacker, Entity countered, DamageSource counteredDamageSource) {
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

            attacker.playSound((SoundEvent)JSoundRegistry.STW_LAUGH.get(), 1.0F, 1.0F);
            attacker.playSound((SoundEvent)JSoundRegistry.STW_ZAP.get(), 1.0F, 1.0F);
            attacker.cancelMove();
            attacker.desummon();
         }
      }
   }

   @NonNull
   protected STWCounterAttack<A> getThis() {
      return this;
   }

   @NonNull
   public STWCounterAttack<A> copy() {
      return this.copyExtras(new STWCounterAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<STWCounterAttack<?>> {
      public static final STWCounterAttack.Type INSTANCE = new STWCounterAttack.Type();

      @NonNull
      @Override
      protected App<Mu<STWCounterAttack<?>>, STWCounterAttack<?>> buildCodec(Instance<STWCounterAttack<?>> instance) {
         return this.baseDefault(instance, STWCounterAttack::new);
      }
   }
}
