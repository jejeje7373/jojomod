package net.arna.jcraft.common.attack.moves.thehand;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class EraseSpaceAttack<A extends StandEntity<? extends A, ?>> extends AbstractEraseAttack<EraseSpaceAttack<A>, A> {
   public EraseSpaceAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.mobilityType = MobilityType.DASH;
   }

   @NonNull
   @Override
   public MoveType<EraseSpaceAttack<A>> getMoveType() {
      return EraseSpaceAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      Vec3 rotVec = user.getLookAngle();
      Vec3 eyePos = user.position().add(GravityChangerAPI.getEyeOffset(user));
      HitResult hitResult = JUtils.raycastAll(attacker, eyePos, eyePos.add(rotVec.scale(16.0)), Fluid.NONE);
      if (hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) {
         Entity hitEntity = JUtils.getUserIfStand(((EntityHitResult)hitResult).getEntity());
         JUtils.addVelocity(hitEntity, rotVec.scale(-1.25));
         hitEntity.setOnGround(false);
         if (hitEntity instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 5, 0, true, false));
         }
      } else {
         JUtils.addVelocity(user, rotVec.scale(1.25));
      }

      return targets;
   }

   @NonNull
   protected EraseSpaceAttack<A> getThis() {
      return this;
   }

   @NonNull
   public EraseSpaceAttack<A> copy() {
      return this.copyExtras(
         new EraseSpaceAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<EraseSpaceAttack<?>> {
      public static final EraseSpaceAttack.Type INSTANCE = new EraseSpaceAttack.Type();

      @NotNull
      @Override
      protected App<Mu<EraseSpaceAttack<?>>, EraseSpaceAttack<?>> buildCodec(Instance<EraseSpaceAttack<?>> instance) {
         return this.attackDefault(instance, EraseSpaceAttack::new);
      }
   }
}
