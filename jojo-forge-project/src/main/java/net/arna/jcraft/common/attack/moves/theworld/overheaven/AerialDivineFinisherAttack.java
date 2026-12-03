package net.arna.jcraft.common.attack.moves.theworld.overheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.phys.Vec3;

public final class AerialDivineFinisherAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<AerialDivineFinisherAttack<A>, A> {
   public AerialDivineFinisherAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<AerialDivineFinisherAttack<A>> getMoveType() {
      return AerialDivineFinisherAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      attacker.getUserOrThrow().addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10, 2, true, false));
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      Vec3 heightOffset = this.getOffsetHeightPos(attacker);
      RandomSource random = attacker.getBaseEntity().getRandom();

      for (int i = 0; i < 8; i++) {
         KnifeProjectile knife = new KnifeProjectile(attacker.getBaseEntity().level(), user);
         knife.setLightning(true);
         knife.pickup = Pickup.CREATIVE_ONLY;
         knife.explosive = true;
         knife.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 2.0F - (float)i / 8.0F, 1.0F);
         knife.setPos(heightOffset.add(random.triangle(0.0, 0.5), random.triangle(0.0, 0.5), random.triangle(0.0, 0.5)));
         attacker.getBaseEntity().level().addFreshEntity(knife);
      }

      return targets;
   }

   @NonNull
   protected AerialDivineFinisherAttack<A> getThis() {
      return this;
   }

   @NonNull
   public AerialDivineFinisherAttack<A> copy() {
      return this.copyExtras(
         new AerialDivineFinisherAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<AerialDivineFinisherAttack<?>> {
      public static final AerialDivineFinisherAttack.Type INSTANCE = new AerialDivineFinisherAttack.Type();

      @NonNull
      @Override
      protected App<Mu<AerialDivineFinisherAttack<?>>, AerialDivineFinisherAttack<?>> buildCodec(Instance<AerialDivineFinisherAttack<?>> instance) {
         return this.attackDefault(instance, AerialDivineFinisherAttack::new);
      }
   }
}
