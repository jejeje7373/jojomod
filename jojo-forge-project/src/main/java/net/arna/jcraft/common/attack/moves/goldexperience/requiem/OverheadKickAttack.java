package net.arna.jcraft.common.attack.moves.goldexperience.requiem;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class OverheadKickAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<OverheadKickAttack<A>, A> {
   public OverheadKickAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.hitSpark = JParticleType.HIT_SPARK_3;
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      JUtils.addVelocity(target, 0.0, -1.0, 0.0);
      target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 5, 23, false, false));
   }

   @NotNull
   @Override
   public MoveType<OverheadKickAttack<A>> getMoveType() {
      return OverheadKickAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected OverheadKickAttack<A> getThis() {
      return this;
   }

   @NonNull
   public OverheadKickAttack<A> copy() {
      return this.copyExtras(
         new OverheadKickAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<OverheadKickAttack<?>> {
      public static final OverheadKickAttack.Type INSTANCE = new OverheadKickAttack.Type();

      @NotNull
      @Override
      protected App<Mu<OverheadKickAttack<?>>, OverheadKickAttack<?>> buildCodec(Instance<OverheadKickAttack<?>> instance) {
         return this.attackDefault(instance, OverheadKickAttack::new);
      }
   }
}
