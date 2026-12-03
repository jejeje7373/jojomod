package net.arna.jcraft.common.attack.moves.hierophantgreen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.arna.jcraft.common.entity.projectile.EmeraldProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class EmeraldSplashAttack<A extends IAttacker<? extends A, ?>> extends AbstractMultiHitAttack<EmeraldSplashAttack<A>, A> {
   private final float speed;
   private final boolean isSuper;
   private boolean reflect = false;

   public EmeraldSplashAttack(
      int cooldown, int duration, float moveDistance, float damage, int stun, float knockback, float offset, IntSet hitMoments, float speed, boolean isSuper
   ) {
      super(cooldown, duration, moveDistance, damage, stun, 0.0F, knockback, offset, hitMoments);
      this.speed = speed;
      this.isSuper = isSuper;
      this.ranged = true;
   }

   public EmeraldSplashAttack<A> withReflect() {
      return this.withReflect(true);
   }

   public EmeraldSplashAttack<A> withReflect(boolean reflect) {
      this.reflect = reflect;
      return this;
   }

   @NotNull
   @Override
   public MoveType<EmeraldSplashAttack<A>> getMoveType() {
      return EmeraldSplashAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      int emeraldCount = 3 + this.getChargeTime() / 10;

      for (int i = 0; i < emeraldCount; i++) {
         EmeraldProjectile emerald = new EmeraldProjectile(baseEntity.level(), user);
         emerald.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, this.speed, 5.0F);
         Vec3 heightOffset = GravityChangerAPI.getEyeOffset(user).scale(0.75);
         emerald.setPos(baseEntity.position().add(heightOffset));
         if (this.reflect) {
            emerald.withReflect();
         }

         baseEntity.level().addFreshEntity(emerald);
      }

      return Set.of();
   }

   @NonNull
   protected EmeraldSplashAttack<A> getThis() {
      return this;
   }

   @NonNull
   public EmeraldSplashAttack<A> copy() {
      EmeraldSplashAttack<A> emeraldSplashAttack = this.copyExtras(
         new EmeraldSplashAttack<>(
            this.getCooldown(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getKnockback(),
            this.getOffset(),
            this.getHitMoments(),
            this.speed,
            this.isSuper
         )
      );
      if (this.reflect) {
         emeraldSplashAttack.withReflect();
      }

      return emeraldSplashAttack;
   }

   public float getSpeed() {
      return this.speed;
   }

   public boolean isSuper() {
      return this.isSuper;
   }

   public boolean isReflect() {
      return this.reflect;
   }

   public static class Type extends AbstractMultiHitAttack.Type<EmeraldSplashAttack<?>> {
      public static final EmeraldSplashAttack.Type INSTANCE = new EmeraldSplashAttack.Type();

      @NotNull
      @Override
      protected App<Mu<EmeraldSplashAttack<?>>, EmeraldSplashAttack<?>> buildCodec(Instance<EmeraldSplashAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.knockback(),
               this.offset(),
               this.hitMoments(),
               Codec.FLOAT.fieldOf("speed").forGetter(EmeraldSplashAttack::getSpeed),
               Codec.BOOL.fieldOf("is_super").forGetter(EmeraldSplashAttack::isSuper),
               Codec.BOOL.optionalFieldOf("reflect", false).forGetter(EmeraldSplashAttack::isReflect)
            )
            .apply(
               instance,
               this.applyAttackExtras(
                  (cooldown, duration, moveDistance, damage, stun, knockback, offset, hitMoments, speed, isSuper, reflect) -> new EmeraldSplashAttack(
                           cooldown, duration, moveDistance, damage, stun, knockback, offset, hitMoments, speed, isSuper
                        )
                        .withReflect(reflect)
               )
            );
      }
   }
}
