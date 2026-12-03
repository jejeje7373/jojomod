package net.arna.jcraft.common.attack.moves.killerqueen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonBombTrackerComponent;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class BombPlantAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<BombPlantAttack<A>, A> {
   private static final Vec3 halfBox = new Vec3(0.5, 0.5, 0.5);

   public BombPlantAttack(int cooldown, int windup, int duration, float moveDistance, int stun, float hitboxSize, float offset) {
      super(cooldown, windup, duration, moveDistance, 0.0F, stun, hitboxSize, 0.0F, offset);
   }

   @NotNull
   @Override
   public MoveType<BombPlantAttack<A>> getMoveType() {
      return BombPlantAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      CommonBombTrackerComponent.BombData mainBomb = JComponentPlatformUtils.getBombTracker(user).getMainBomb();
      Set<LivingEntity> targets = super.perform(attacker, user);
      Vec3 rotVec = getRotVec(attacker);
      LivingEntity baseEntity = attacker.getBaseEntity();
      Vec3 boxCenter = baseEntity.position()
         .add(RotationUtil.vecPlayerToWorld(new Vec3(0.0, (double)baseEntity.getBbHeight() * 0.66, 0.0), GravityChangerAPI.getGravityDirection(baseEntity)))
         .add(rotVec);
      targets.stream()
         .findFirst()
         .map(JUtils::getUserIfStand)
         .map(e -> (Entity) e)
         .or(
            () -> {
               List<Entity> hit = baseEntity.level()
                  .getEntitiesOfClass(
                     Entity.class,
                     new AABB(boxCenter.subtract(halfBox), boxCenter.add(halfBox)),
                     EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != baseEntity && e != user)
                  );
               return hit.isEmpty() ? Optional.<Entity>empty() : Optional.of(hit.get(0));
            }
         )
         .ifPresentOrElse(mainBomb::setBomb, () -> {
            BlockPos closePos = BlockPos.containing(boxCenter.subtract(rotVec));
            BlockPos farPos = BlockPos.containing(boxCenter);
            BlockState blockState = baseEntity.level().getBlockState(closePos);
            if (blockState.isAir()) {
               blockState = baseEntity.level().getBlockState(farPos);
               if (!blockState.isAir()) {
                  mainBomb.setBomb(farPos);
               }
            } else {
               mainBomb.setBomb(closePos);
            }
         });
      return targets;
   }

   @NonNull
   protected BombPlantAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BombPlantAttack<A> copy() {
      return this.copyExtras(
         new BombPlantAttack<>(
            this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getStun(), this.getHitboxSize(), this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<BombPlantAttack<?>> {
      public static final BombPlantAttack.Type INSTANCE = new BombPlantAttack.Type();

      @NotNull
      @Override
      protected App<Mu<BombPlantAttack<?>>, BombPlantAttack<?>> buildCodec(Instance<BombPlantAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.stun(),
               this.hitboxSize(),
               this.offset()
            )
            .apply(instance, this.applyAttackExtras(BombPlantAttack::new));
      }
   }
}
