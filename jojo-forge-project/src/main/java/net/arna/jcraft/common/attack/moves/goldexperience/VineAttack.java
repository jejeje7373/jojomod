package net.arna.jcraft.common.attack.moves.goldexperience;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.projectile.GEVinesEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class VineAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<VineAttack<A>, A> {
   public VineAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NotNull
   @Override
   public MoveType<VineAttack<A>> getMoveType() {
      return VineAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity baseEntity = attacker.getBaseEntity();
      if (user.onGround() || !baseEntity.getFeetBlockState().isAir()) {
         Vec3 direction = user.getLookAngle();
         GEVinesEntity vines = new GEVinesEntity(baseEntity.level(), user, direction.scale(0.35));
         Direction gravity = GravityChangerAPI.getGravityDirection(baseEntity);
         GravityChangerAPI.setDefaultGravityDirection(vines, gravity);
         Vec3 midPos = RotationUtil.vecPlayerToWorld(0.0, (double)baseEntity.getBbHeight() * 0.45, 0.0, gravity);
         double e = direction.x;
         double f = direction.y;
         double g = direction.z;
         double l = direction.horizontalDistance();
         vines.moveTo(
            baseEntity.getX() + midPos.x,
            baseEntity.getY() + midPos.y,
            baseEntity.getZ() + midPos.z,
            (float)(Mth.atan2(e, g) * 57.2957763671875),
            (float)(Mth.atan2(f, l) * 57.2957763671875)
         );
         vines.setDeltaMovement(direction.scale(0.5));
         baseEntity.level().addFreshEntity(vines);
      }

      return targets;
   }

   @NonNull
   protected VineAttack<A> getThis() {
      return this;
   }

   @NonNull
   public VineAttack<A> copy() {
      return this.copyExtras(
         new VineAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<VineAttack<?>> {
      public static final VineAttack.Type INSTANCE = new VineAttack.Type();

      @NotNull
      @Override
      protected App<Mu<VineAttack<?>>, VineAttack<?>> buildCodec(Instance<VineAttack<?>> instance) {
         return this.attackDefault(instance, VineAttack::new);
      }
   }
}
