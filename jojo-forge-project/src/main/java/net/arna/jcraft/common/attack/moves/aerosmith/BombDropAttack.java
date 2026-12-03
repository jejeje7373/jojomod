package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.Products.P3;
import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import javax.annotation.Nullable;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.entity.projectile.AerobombProjectile;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class BombDropAttack extends AbstractMove<BombDropAttack, AerosmithEntity> {
   public static final float BASE_DROP_RANGE = 1.75F;
   public static final float DROP_RANGE_INCREASE = 0.01F;
   private float range;
   private float dropRange;
   @Nullable
   private Vec3 dropLocation;

   public BombDropAttack(int cooldown, float range) {
      super(cooldown, 0, 0, 0.0F);
      this.withRange(range);
   }

   public BombDropAttack withRange(float range) {
      this.range = range;
      return this.getThis();
   }

   @NonNull
   public Set<LivingEntity> perform(AerosmithEntity attacker, LivingEntity user) {
      if (user != null) {
         Vec3 userEyePos = user.position().add(GravityChangerAPI.getEyeOffset(user));
         Vec3 rotVec = user.getLookAngle();
         HitResult goal = JUtils.raycastAll(
            user, userEyePos, userEyePos.add(rotVec.scale((double)this.getRange())), Fluid.NONE, EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(EntitySelector.NO_SPECTATORS)
         );
         this.dropLocation = goal.getLocation().add(0.0, 6.0, 0.0);
         attacker.setFlyState(AerosmithEntity.FlyState.FLYBY);
         attacker.lookAt(Anchor.FEET, this.dropLocation);
         attacker.setFlyTarget(this.dropLocation);
         this.dropRange = 1.75F;
         if (!attacker.isRemote()) {
            attacker.setRemote(true);
         }
      }

      return Set.of();
   }

   public void tick(AerosmithEntity attacker) {
      if (this.dropLocation == null) {
         this.dropRange = 1.75F;
      } else {
         Vec3 pos = attacker.position();
         double dx = pos.x - this.dropLocation.x;
         double dz = pos.z - this.dropLocation.z;
         double horizontalDistSqr = dx * dx + dz * dz;
         float rangeSqr = this.dropRange * this.dropRange;
         if (horizontalDistSqr <= (double)rangeSqr && pos.y >= this.dropLocation.y && !attacker.isInWall()) {
            attacker.playSound((SoundEvent)JSoundRegistry.AS_BOMB_DROP.get());
            this.dropBomb(attacker);
            this.dropLocation = null;
            attacker.setFlyState(AerosmithEntity.FlyState.RETURN);
         }

         this.dropRange += 0.01F;
      }
   }

   private void dropBomb(AerosmithEntity attacker) {
      AerobombProjectile bomb = new AerobombProjectile(attacker.level());
      bomb.setOwner((Entity)(attacker.hasUser() ? attacker.getUserOrThrow() : attacker));
      bomb.setPos(attacker.position().subtract(0.0, 1.0, 0.0));
      bomb.setXRot(attacker.getXRot());
      bomb.xRotO = attacker.xRotO;
      bomb.setYRot(attacker.getYRot());
      bomb.yRotO = attacker.yRotO;
      bomb.setDeltaMovement(attacker.getDeltaMovement().scale(0.25));
      attacker.level().addFreshEntity(bomb);
   }

   @NonNull
   @Override
   public MoveType<BombDropAttack> getMoveType() {
      return BombDropAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected BombDropAttack getThis() {
      return this;
   }

   @NonNull
   public BombDropAttack copy() {
      return this.copyExtras(new BombDropAttack(this.getCooldown(), this.getRange()));
   }

   public void clearDropLocation() {
      this.dropLocation = null;
   }

   public float getRange() {
      return this.range;
   }

   public float getDropRange() {
      return this.dropRange;
   }

   @Nullable
   public Vec3 getDropLocation() {
      return this.dropLocation;
   }

   public void setDropLocation(@Nullable Vec3 dropLocation) {
      this.dropLocation = dropLocation;
   }

   public static class Type extends AbstractMove.Type<BombDropAttack> {
      public static final BombDropAttack.Type INSTANCE = new BombDropAttack.Type();

      protected RecordCodecBuilder<BombDropAttack, Float> range() {
         return Codec.FLOAT.fieldOf("range").forGetter(BombDropAttack::getRange);
      }

      protected P3<Mu<BombDropAttack>, BaseMoveExtras, Integer, Float> bombDefault(Instance<BombDropAttack> instance) {
         return instance.group(this.extras(), this.cooldown(), this.range());
      }

      @NonNull
      @Override
      protected App<Mu<BombDropAttack>, BombDropAttack> buildCodec(Instance<BombDropAttack> instance) {
         return this.bombDefault(instance).apply(instance, this.applyExtras(BombDropAttack::new));
      }
   }
}
