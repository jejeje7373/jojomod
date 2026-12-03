package net.arna.jcraft.common.attack.moves.cmoon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.Gravity;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.Direction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class GravPunchAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<GravPunchAttack<A>, A> {
   public static final String GRAVITY_SOURCE = "jcraft$" + GravPunchAttack.class.getSimpleName();

   public GravPunchAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.hitSpark = JParticleType.INVERTED_HIT_SPARK_3;
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      Direction oppositeGravity = GravityChangerAPI.getGravityDirection(target).getOpposite();
      GravityChangerAPI.addGravity(target, new Gravity(oppositeGravity, 2, 60, GRAVITY_SOURCE));
      target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.WEIGHTLESS.get(), 60, 0, true, false));
      JUtils.setVelocity(
         target, (double)oppositeGravity.getStepX() * 0.2, (double)oppositeGravity.getStepY() * 0.2, (double)oppositeGravity.getStepZ() * 0.2
      );
   }

   @Override
   public void performHook(A attacker, Set<LivingEntity> targets, Set<AABB> boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector) {
      if (targets.isEmpty()) {
         JCraft.stun(attacker.getUserOrThrow(), 15, 0);
      } else {
         LivingEntity baseEntity = attacker.getBaseEntity();
         JComponentPlatformUtils.getShockwaveHandler(baseEntity.level())
            .addShockwave(forwardPos, new Vec3(GravityChangerAPI.getGravityDirection(baseEntity).step()), 3.0F);
      }
   }

   @NotNull
   @Override
   public MoveType<GravPunchAttack<A>> getMoveType() {
      return GravPunchAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected GravPunchAttack<A> getThis() {
      return this;
   }

   @NonNull
   public GravPunchAttack<A> copy() {
      return this.copyExtras(
         new GravPunchAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<GravPunchAttack<?>> {
      public static final GravPunchAttack.Type INSTANCE = new GravPunchAttack.Type();

      @NotNull
      @Override
      protected App<Mu<GravPunchAttack<?>>, GravPunchAttack<?>> buildCodec(Instance<GravPunchAttack<?>> instance) {
         return this.attackDefault(instance, GravPunchAttack::new);
      }
   }
}
