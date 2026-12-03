package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.WeakReference;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.projectile.RazorProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class InternalAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<InternalAttack<A>, A> {
   private static final int RAZOR_VOMIT_DURATION = 20;
   private WeakReference<LivingEntity> razorTarget;
   private int razorTime;

   public InternalAttack(int cooldown, int windup, int duration) {
      super(cooldown, windup, duration, 0.0F);
      this.manualCooldown = true;
   }

   @NonNull
   @Override
   public MoveType<InternalAttack<A>> getMoveType() {
      return InternalAttack.Type.INSTANCE.cast();
   }

   @Override
   public void tick(A attacker) {
      LivingEntity target = this.razorTarget == null ? null : this.razorTarget.get();
      if (this.razorTime > 0 && target != null && target.isAlive()) {
         if (this.razorTime % 2 == 0) {
            RazorProjectile razor = new RazorProjectile(attacker.getBaseEntity().level(), attacker.getUserOrThrow());
            razor.setPos(target.position().add(GravityChangerAPI.getEyeOffset(target)));
            JUtils.shoot(razor, attacker.getUserOrThrow(), target.getXRot(), target.getYRot(), target.getRandom().nextFloat() - 0.5F, 0.5F, 30.0F);
            attacker.getBaseEntity().level().addFreshEntity(razor);
         }

         this.razorTime--;
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Vec3 eyePos = user.position().add(GravityChangerAPI.getEyeOffset(user));
      Vec3 rotVec = user.getLookAngle();
      if (JUtils.raycastAll(user, eyePos, eyePos.add(rotVec.scale(12.0)), Fluid.NONE, EntitySelector.LIVING_ENTITY_STILL_ALIVE) instanceof EntityHitResult entityHitResult
         && entityHitResult.getEntity() instanceof LivingEntity living) {
         LivingEntity target = JUtils.getUserIfStand(living);
         if (target.hasEffect((MobEffect)JStatusRegistry.HYPOXIA.get())) {
            if (user instanceof ServerPlayer serverPlayer) {
               serverPlayer.displayClientMessage(Component.literal("Cannot attack hypoxic targets."), true);
            }
         } else {
            ServerLevel serverWorld = (ServerLevel)user.level();
            double x = target.getX();
            double y = target.getY();
            double z = target.getZ();
            RandomSource random = attacker.getBaseEntity().getRandom();

            for (int i = 0; i < 3; i++) {
               JCraft.createParticle(serverWorld, x + random.nextGaussian(), y + random.nextGaussian(), z + random.nextGaussian(), JParticleType.SWEEP_ATTACK);
            }

            Attacks.damage(attacker.getBaseEntity(), 3.5F, serverWorld.damageSources().sting(user), target);
            target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.HYPOXIA.get(), 60, 0, false, true));
            JComponentPlatformUtils.getCooldowns(user).setCooldown(this.getMoveClass().getDefaultCooldownType(), this.getCooldown());
            this.razorTarget = new WeakReference<>(target);
            this.razorTime = 20;
         }
      }

      return Set.of();
   }

   @NonNull
   protected InternalAttack<A> getThis() {
      return this;
   }

   @NonNull
   public InternalAttack<A> copy() {
      return this.copyExtras(new InternalAttack<>(this.getCooldown(), this.getWindup(), this.getDuration()));
   }

   public static class Type extends AbstractMove.Type<InternalAttack<?>> {
      public static final InternalAttack.Type INSTANCE = new InternalAttack.Type();

      @NonNull
      @Override
      protected App<Mu<InternalAttack<?>>, InternalAttack<?>> buildCodec(Instance<InternalAttack<?>> instance) {
         return instance.group(this.extras(), this.cooldown(), this.windup(), this.duration()).apply(instance, this.applyExtras(InternalAttack::new));
      }
   }
}
