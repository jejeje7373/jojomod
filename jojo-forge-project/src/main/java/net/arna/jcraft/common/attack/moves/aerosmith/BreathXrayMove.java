package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.Products.P5;
import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import java.util.List;
import java.util.Random;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.misc.BoundSoundPlayer;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.client.particle.BreathParticle;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class BreathXrayMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<BreathXrayMove<A>, A> {
   private final Object2IntMap<LivingEntity> detected = new Object2IntOpenHashMap(32);
   private boolean active = true;
   private float range;
   private float scanAngle = 0.0F;
   private boolean requireRemote;

   public BreathXrayMove(int cooldown, float moveDistance, float range, boolean requireRemote) {
      super(cooldown, 0, 0, moveDistance);
      this.range = range;
      this.requireRemote = requireRemote;
   }

   public BreathXrayMove<A> withRange(float range) {
      this.range = range;
      return this.getThis();
   }

   public BreathXrayMove<A> withRequireRemote(boolean require) {
      this.requireRemote = require;
      return this.getThis();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      this.active = !this.active;
   }

   @Override
   public void tick(A attacker) {
      ObjectIterator<Entry<LivingEntity>> iterator = this.detected.object2IntEntrySet().iterator();

      while (iterator.hasNext()) {
         Entry<LivingEntity> entry = (Entry<LivingEntity>)iterator.next();
         int remainingTicks = entry.getIntValue() - 1;
         if (remainingTicks > 0) {
            entry.setValue(remainingTicks);
         } else {
            iterator.remove();
         }
      }

      float prevScanAngle = this.scanAngle;
      this.scanAngle += 0.1F;
      this.scanAngle %= 6.2831855F;
      if (this.active && (!this.requireRemote || attacker.isRemote())) {
         LivingEntity base = attacker.getBaseEntity();
         LivingEntity user = attacker.getUser();
         if (base != null && user instanceof ServerPlayer serverPlayer) {
            if (prevScanAngle > this.scanAngle) {
               Random random = new Random();
               float volume = 0.25F - random.nextFloat() * 0.1F;
               float pitch = 1.0F - random.nextFloat() * 0.1F;
               BoundSoundPlayer.playSoundFrom(user, (SoundEvent)JSoundRegistry.AS_RADAR_SCAN.get(), SoundSource.PLAYERS, volume, pitch, List.of(serverPlayer));
            }

            Vec3 pos = base.position();
            boolean doPing = false;

            for (Entity entity : base.level().getEntities().getAll()) {
               if (!(entity.distanceToSqr(pos) > (double)(this.range * this.range))
                  && !entity.getType().is(JTagRegistry.DOESNT_BREATHE)
                  && entity != user
                  && entity != base
                  && !JUtils.inTimeErase(entity)
                  && !entity.isSpectator()
                  && entity instanceof LivingEntity) {
                  LivingEntity living = (LivingEntity)entity;
                  Vec3 target = living.position().add(GravityChangerAPI.getEyeOffset(living));
                  if (this.withinScanArc(pos, base.getLookAngle(), target, this.scanAngle, 0.5235987715423107)) {
                     boolean inLineOfSight = living.hasLineOfSight(base);
                     if (!this.detected.containsKey(living) && inLineOfSight) {
                        doPing = true;
                     }

                     this.detected.put(living, 20);
                     float scale = this.calculateBreathScale(living, inLineOfSight) / 7.0F;
                     displayBreathParticle(serverPlayer, target, scale);
                  }
               }
            }

            if (doPing) {
               playPingSound(serverPlayer);
            }
         }
      }
   }

   private float calculateBreathScale(LivingEntity entity, boolean inLineOfSight) {
      float scale = 1.0F;
      scale *= Math.min(entity.getMaxHealth() / 10.0F, 10.0F);
      scale *= entity.getHealth() / entity.getMaxHealth() * 0.5F + 0.5F;
      double velocity = entity.getDeltaMovement().length();
      scale *= (float)(velocity * 5.0 + 0.800000011920929);
      scale *= inLineOfSight ? 2.0F : 1.0F;
      scale *= entity.isDiscrete() ? 0.25F : 1.0F;
      scale *= !entity.getPassengers().isEmpty() && !(entity instanceof Player) ? 2.0F : 1.0F;
      MobEffectInstance effect = entity.getEffect((MobEffect)JStatusRegistry.HYPOXIA.get());
      int hypoxialLevel;
      if (effect != null) {
         hypoxialLevel = effect.getAmplifier() + 1;
      } else {
         hypoxialLevel = 0;
      }

      for (int i = 0; i < hypoxialLevel; i++) {
         scale *= 0.5F;
      }

      return scale;
   }

   private boolean withinScanArc(Vec3 origin, Vec3 lookVec, Vec3 target, float theta, double sweepArc) {
      Vec3 dirToTarget = target.subtract(origin).normalize();
      double attackerYaw = Math.atan2(lookVec.z, lookVec.x);
      double targetYaw = Math.atan2(dirToTarget.z, dirToTarget.x);
      double currentSweepHeading = attackerYaw + (double)theta;
      double angleDiff = targetYaw - currentSweepHeading;

      while (angleDiff <= -3.141592653589793) {
         angleDiff += 6.283185307179586;
      }

      while (angleDiff > 3.141592653589793) {
         angleDiff -= 6.283185307179586;
      }

      return Math.abs(angleDiff) <= sweepArc / 2.0;
   }

   public static void displayBreathParticle(@NonNull ServerPlayer serverPlayer, @NonNull Vec3 target, float scale) {
      if (serverPlayer == null) {
         throw new NullPointerException("serverPlayer is marked non-null but is null");
      } else if (target == null) {
         throw new NullPointerException("target is marked non-null but is null");
      } else {
         serverPlayer.serverLevel()
            .sendParticles(serverPlayer, new BreathParticle.Options(scale), true, target.x, target.y, target.z, 1, 0.0, 0.0, 0.0, 0.0);
      }
   }

   public static void playPingSound(@NonNull ServerPlayer serverPlayer) {
      if (serverPlayer == null) {
         throw new NullPointerException("serverPlayer is marked non-null but is null");
      } else {
         Random random = new Random();
         float volume = 0.8F - random.nextFloat() * 0.2F;
         float pitch = 1.0F - random.nextFloat() * 0.2F;
         BoundSoundPlayer.playSoundFrom(serverPlayer, (SoundEvent)JSoundRegistry.AS_RADAR_PING.get(), SoundSource.PLAYERS, volume, pitch, List.of(serverPlayer));
      }
   }

   @NonNull
   @Override
   public MoveType<BreathXrayMove<A>> getMoveType() {
      return BreathXrayMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      return Set.of();
   }

   @NonNull
   protected BreathXrayMove<A> getThis() {
      return this;
   }

   @NonNull
   public BreathXrayMove<A> copy() {
      return this.copyExtras(new BreathXrayMove<>(this.getCooldown(), this.getMoveDistance(), this.getRange(), this.isRequireRemote()));
   }

   public Object2IntMap<LivingEntity> getDetected() {
      return this.detected;
   }

   public boolean isActive() {
      return this.active;
   }

   public float getRange() {
      return this.range;
   }

   public boolean isRequireRemote() {
      return this.requireRemote;
   }

   public static class Type extends AbstractMove.Type<BreathXrayMove<?>> {
      public static final BreathXrayMove.Type INSTANCE = new BreathXrayMove.Type();

      protected RecordCodecBuilder<BreathXrayMove<?>, Float> range() {
         return Codec.FLOAT.fieldOf("range").forGetter(BreathXrayMove::getRange);
      }

      protected RecordCodecBuilder<BreathXrayMove<?>, Boolean> requireRemote() {
         return Codec.BOOL.fieldOf("requireRemote").forGetter(BreathXrayMove::isRequireRemote);
      }

      protected P5<Mu<BreathXrayMove<?>>, BaseMoveExtras, Integer, Float, Float, Boolean> xrayDefault(Instance<BreathXrayMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown(), this.moveDistance(), this.range(), this.requireRemote());
      }

      @NotNull
      @Override
      protected App<Mu<BreathXrayMove<?>>, BreathXrayMove<?>> buildCodec(Instance<BreathXrayMove<?>> instance) {
         return this.xrayDefault(instance).apply(instance, this.applyExtras(BreathXrayMove::new));
      }
   }
}
