package net.arna.jcraft.common.attack.moves.theworld.overheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.stand.TheWorldOverHeavenEntity;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class OverwriteAttack extends AbstractSimpleAttack<OverwriteAttack, TheWorldOverHeavenEntity> {
   public static final double NO_LOOK_RANGE = 512.0;
   private final List<OverwriteAttack.Overwrite> overwrites = new ArrayList<>();

   public OverwriteAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   public void tick(TheWorldOverHeavenEntity attacker) {
      if (attacker.hasUser()) {
         LivingEntity user = attacker.getUserOrThrow();
         RandomSource random = attacker.getRandom();
         if (user instanceof Mob && attacker.getState() == TheWorldOverHeavenEntity.State.CHARGE_OVERWRITE && random.nextBoolean()) {
            attacker.initMove(random.nextBoolean() ? MoveClass.SPECIAL1 : MoveClass.SPECIAL2);
         }

         int moveStun = attacker.getMoveStun();
         if (moveStun <= 0 && attacker.getOverwriteType() != 0) {
            attacker.setOverwriteType(0);
         }

         this.overwrites.removeIf(OverwriteAttack.Overwrite::isInvalid);

         for (OverwriteAttack.Overwrite overwrite : this.overwrites) {
            overwrite.tick();
            LivingEntity entity = overwrite.getEntity();
            if (JUtils.isBlocking(entity)) {
               return;
            }

            AABB box = entity.getBoundingBox().expandTowards(entity.getViewVector(1.0F).scale(512.0)).inflate(1.0);
            EntityHitResult hitResult = ProjectileUtil.getEntityHitResult(
               entity, entity.getEyePosition(), entity.getEyePosition().add(entity.getLookAngle().scale(512.0)), box, EntitySelector.NO_CREATIVE_OR_SPECTATOR, 512.0
            );
            if (hitResult != null) {
               Entity lookEntity = hitResult.getEntity();
               if (lookEntity == user || lookEntity == attacker) {
                  entity.lookAt(
                     Anchor.EYES,
                     attacker.getEyePosition().add((double)(random.nextInt() * 10), (double)(random.nextInt() * 10), (double)(random.nextInt() * 10))
                  );
               }
            }
         }
      }
   }

   protected void processTarget(TheWorldOverHeavenEntity attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      switch (attacker.getOverwriteType()) {
         case 1:
            this.overwrites.add(new OverwriteAttack.Overwrite(target, 200));
            break;
         case 2:
            target.setSecondsOnFire(5);
            target.addEffect(new MobEffectInstance(MobEffects.HUNGER, 100, 0, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 0, false, true));
            break;
         case 3:
            target.heal(4.0F);
            if (!(target instanceof Mob)) {
               return;
            }

            JComponentPlatformUtils.getMiscData(target).setSlavedTo(attacker.getUserOrThrow().getUUID());
            this.overwrites.add(new OverwriteAttack.Overwrite(target, 1048576));
      }
   }

   @NonNull
   @Override
   public MoveType<OverwriteAttack> getMoveType() {
      return OverwriteAttack.Type.INSTANCE;
   }

   @NonNull
   protected OverwriteAttack getThis() {
      return this;
   }

   @NonNull
   public OverwriteAttack copy() {
      return this.copyExtras(
         new OverwriteAttack(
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

   private static class Overwrite {
      private final WeakReference<LivingEntity> entity;
      private int time;

      public Overwrite(LivingEntity entity, int time) {
         this.entity = new WeakReference<>(entity);
         this.time = time;
      }

      public void tick() {
         if (this.time > 0) {
            this.time--;
         }
      }

      public LivingEntity getEntity() {
         return this.entity.get();
      }

      public boolean isInvalid() {
         LivingEntity entity = this.getEntity();
         return entity == null || !entity.isAlive() || this.time <= 0;
      }

      public int getTime() {
         return this.time;
      }
   }

   public static class Type extends AbstractSimpleAttack.Type<OverwriteAttack> {
      public static final OverwriteAttack.Type INSTANCE = new OverwriteAttack.Type();

      @NonNull
      @Override
      protected App<Mu<OverwriteAttack>, OverwriteAttack> buildCodec(Instance<OverwriteAttack> instance) {
         return this.attackDefault(instance, OverwriteAttack::new);
      }
   }
}
