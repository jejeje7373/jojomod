package net.arna.jcraft.common.attack.moves.theworld.overheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class SmiteAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<SmiteAttack<A>, A> {
   private final boolean aerial;
   private final int levitationDuration;
   private final int levitationAmplifier;
   private Vec3 lightningPos;
   private WeakReference<LightningBolt> bolt = new WeakReference<>(null);

   public SmiteAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      boolean aerial,
      int levitationDuration,
      int levitationAmplifier
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.aerial = this.ranged = aerial;
      this.levitationDuration = levitationDuration;
      this.levitationAmplifier = levitationAmplifier;
      this.withHitSpark(null);
   }

   @NonNull
   @Override
   public MoveType<SmiteAttack<A>> getMoveType() {
      return SmiteAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      LivingEntity baseEntity = attacker.getBaseEntity();
      LivingEntity user = attacker.getUserOrThrow();
      if (!this.aerial) {
         this.lightningPos = user.position();
      } else {
         Vec3 eP = user.getEyePosition();
         Vec3 rangeMod = user.getLookAngle().scale(24.0);
         EntityHitResult eHit = ProjectileUtil.getEntityHitResult(user, eP, eP.add(rangeMod), user.getBoundingBox().inflate(24.0), EntitySelector.NO_CREATIVE_OR_SPECTATOR, 576.0);
         this.lightningPos = Objects.requireNonNullElseGet(
               eHit, () -> baseEntity.level().clip(new ClipContext(eP, eP.add(rangeMod), Block.COLLIDER, Fluid.NONE, user))
            )
            .getLocation();
      }

      AreaEffectCloud effectCloud = new AreaEffectCloud(
         baseEntity.level(), this.lightningPos.x, this.lightningPos.y, this.lightningPos.z
      );
      effectCloud.setOwner(user);
      effectCloud.setRadius(this.getDamage() / 2.0F);
      effectCloud.setWaitTime(10);
      effectCloud.setRadiusPerTick(-0.5F);
      baseEntity.level().addFreshEntity(effectCloud);
      baseEntity.level()
         .playSound(
            null,
            this.lightningPos.x,
            this.lightningPos.y,
            this.lightningPos.z,
            (SoundEvent)JSoundRegistry.TWOH_CHARGE.get(),
            SoundSource.PLAYERS,
            1.0F,
            1.0F
         );
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, baseEntity.level());
      bolt.setVisualOnly(true);
      bolt.setPos(this.lightningPos);
      this.bolt = new WeakReference<>(bolt);
      Set<LivingEntity> targets = super.perform(attacker, user);
      baseEntity.level().addFreshEntity(bolt);
      return targets;
   }

   @Override
   protected Set<AABB> calculateBoxes(A attacker, LivingEntity user, Vec3 rotVec, Vec3 upVec, Vec3 hPos, Vec3 fPos) {
      return Set.of(createBox(this.lightningPos, (double)this.getHitboxSize()));
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      LightningBolt bolt = this.bolt.get();
      if (bolt != null) {
         target.thunderHit((ServerLevel)attacker.getEntityWorld(), bolt);
         target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, this.levitationDuration, this.levitationAmplifier, true, false));
      }
   }

   @NonNull
   protected SmiteAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SmiteAttack<A> copy() {
      return this.copyExtras(
         new SmiteAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.isAerial(),
            this.levitationDuration,
            this.levitationAmplifier
         )
      );
   }

   public boolean isAerial() {
      return this.aerial;
   }

   public int getLevitationDuration() {
      return this.levitationDuration;
   }

   public int getLevitationAmplifier() {
      return this.levitationAmplifier;
   }

   public Vec3 getLightningPos() {
      return this.lightningPos;
   }

   public WeakReference<LightningBolt> getBolt() {
      return this.bolt;
   }

   public static class Type extends AbstractSimpleAttack.Type<SmiteAttack<?>> {
      public static final SmiteAttack.Type INSTANCE = new SmiteAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SmiteAttack<?>>, SmiteAttack<?>> buildCodec(Instance<SmiteAttack<?>> instance) {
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
               Codec.BOOL.fieldOf("aerial").forGetter(SmiteAttack::isAerial),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("levitation_duration").forGetter(SmiteAttack::getLevitationDuration),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("levitation_amplifier").forGetter(SmiteAttack::getLevitationAmplifier)
            )
            .apply(instance, this.applyAttackExtras(SmiteAttack::new));
      }
   }
}
