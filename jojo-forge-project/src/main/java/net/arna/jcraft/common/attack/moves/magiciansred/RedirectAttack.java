package net.arna.jcraft.common.attack.moves.magiciansred;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.projectile.AnkhProjectile;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;

public final class RedirectAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<RedirectAttack<A>, A> {
   public RedirectAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.mobilityType = MobilityType.TELEPORT;
   }

   @NonNull
   @Override
   public MoveType<RedirectAttack<A>> getMoveType() {
      return RedirectAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      List<AnkhProjectile> ankhs = baseEntity.level().getEntitiesOfClass(AnkhProjectile.class, baseEntity.getBoundingBox().inflate(32.0), EntitySelector.ENTITY_STILL_ALIVE);
      Vec3 eyePos = this.getOffsetHeightPos(attacker);
      if (!ankhs.isEmpty()) {
         Vec3 pos = JUtils.raycastAll(user, eyePos, eyePos.add(user.getLookAngle().scale(24.0)), Fluid.NONE).getLocation();

         for (AnkhProjectile ankh : ankhs) {
            if (ankh.getOwner() == user) {
               ankh.setVariation(false);
               ankh.setDeltaMovement(pos.subtract(ankh.position()).normalize().scale(0.6));
               ankh.hurtMarked = true;
            }
         }
      }

      return Set.of();
   }

   @Override
   public MoveSelectionResult specificMoveSelectionCriterion(
      A attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      return (double)attacker.getBaseEntity().getRandom().nextFloat() > 0.05 ? MoveSelectionResult.STOP : MoveSelectionResult.PASS;
   }

   @NonNull
   protected RedirectAttack<A> getThis() {
      return this;
   }

   @NonNull
   public RedirectAttack<A> copy() {
      return this.copyExtras(new RedirectAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<RedirectAttack<?>> {
      public static final RedirectAttack.Type INSTANCE = new RedirectAttack.Type();

      @NonNull
      @Override
      protected App<Mu<RedirectAttack<?>>, RedirectAttack<?>> buildCodec(Instance<RedirectAttack<?>> instance) {
         return this.baseDefault(instance, RedirectAttack::new);
      }
   }
}
