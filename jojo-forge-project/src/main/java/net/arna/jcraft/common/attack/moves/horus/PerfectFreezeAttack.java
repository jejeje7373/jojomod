package net.arna.jcraft.common.attack.moves.horus;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.projectile.IceBranchProjectile;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;

public class PerfectFreezeAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<PerfectFreezeAttack<A>, A> {
   public PerfectFreezeAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<PerfectFreezeAttack<A>> getMoveType() {
      return PerfectFreezeAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity baseEntity = attacker.getBaseEntity();
      int NUM_BRANCHES = 3;

      for (int i = 0; i < 3; i++) {
         IceBranchProjectile iceBranch = new IceBranchProjectile(baseEntity.level(), user, 0);
         iceBranch.moveTo(baseEntity.getX(), baseEntity.getY(), baseEntity.getZ(), -baseEntity.getYRot() + 180.0F, -baseEntity.getXRot());
         iceBranch.setYRot(iceBranch.getYRot() + 360.0F * (float)i / 3.0F);
         baseEntity.level().addFreshEntity(iceBranch);
      }

      baseEntity.level().getEntitiesOfClass(Projectile.class, baseEntity.getBoundingBox().inflate(5.0)).forEach(p -> JUtils.setVelocity(p, 0.0, 0.0, 0.0));
      JCraft.createParticle((ServerLevel)baseEntity.level(), baseEntity.getX(), baseEntity.getY(), baseEntity.getZ(), JParticleType.FLASH);
      targets.forEach(t -> t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, false, true)));
      return targets;
   }

   @NonNull
   protected PerfectFreezeAttack<A> getThis() {
      return this;
   }

   @NonNull
   public PerfectFreezeAttack<A> copy() {
      return this.copyExtras(
         new PerfectFreezeAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<PerfectFreezeAttack<?>> {
      public static final PerfectFreezeAttack.Type INSTANCE = new PerfectFreezeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<PerfectFreezeAttack<?>>, PerfectFreezeAttack<?>> buildCodec(Instance<PerfectFreezeAttack<?>> instance) {
         return this.attackDefault(instance, PerfectFreezeAttack::new);
      }
   }
}
