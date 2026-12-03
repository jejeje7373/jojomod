package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.api.attack.moves.AbstractChargeAttack;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class ChargeBarrageAttack<A extends IAttacker<? extends A, ?>> extends AbstractBarrageAttack<ChargeBarrageAttack<A>, A> {
   private final float originalMoveDistance;
   private final boolean quadraticMovement;

   public ChargeBarrageAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      int interval,
      boolean quadraticMovement
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval);
      this.originalMoveDistance = moveDistance;
      this.quadraticMovement = quadraticMovement;
      this.withStunType(StunType.BURSTABLE);
      this.copyOnUse = true;
      this.charge = true;
      this.ranged = true;
      this.inflictsSlowness = false;
   }

   @NonNull
   @Override
   public MoveType<ChargeBarrageAttack<A>> getMoveType() {
      return ChargeBarrageAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      this.withMoveDistance(this.originalMoveDistance);
   }

   @Override
   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      Entity attackerEntity = attacker.getBaseEntity();
      if (attackerEntity instanceof StandEntity<?, ?> stand) {
         this.tickChargeBarrageAttack(stand, moveStun < this.getWindupPoint(), this.getMoveDistance(), this.getWindupPoint(), moveStun);
      } else {
         JCraft.LOGGER.error("Trying to tick ChargeBarrageAttack on non-stand entity; {}", attackerEntity);
      }
   }

   private Vec3 advanceChargePos(StandEntity<?, ?> attacker, float moveDistance, int windupPoint, int moveStun) {
      return this.quadraticMovement
         ? attacker.position().add(getRotVec(attacker).scale((double)(moveDistance * (float)moveStun / (float)(windupPoint * windupPoint))))
         : attacker.position().add(getRotVec(attacker).scale((double)(moveDistance / (float)windupPoint)));
   }

   private void tickChargeBarrageAttack(StandEntity<?, ?> attacker, boolean shouldPerform, float moveDistance, int windupPoint, int moveStun) {
      if (shouldPerform) {
         Vec3 newPos = this.advanceChargePos(attacker, moveDistance, windupPoint, moveStun);
         attacker.setFreePos(new Vector3f((float)newPos.x, (float)newPos.y, (float)newPos.z));
         attacker.setFree(true);
      } else {
         AbstractChargeAttack.prepDetachmentMove(attacker, attacker.getUserOrThrow());
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      Entity attackerEntity = attacker.getBaseEntity();
      if (!targets.isEmpty() && attackerEntity != null) {
         Vec3 avgPos = Vec3.ZERO;
         float c = 0.0F;

         for (LivingEntity target : targets) {
            avgPos = avgPos.add(target.position());
            c++;
         }

         avgPos = avgPos.scale((double)(1.0F / c));
         attackerEntity.lookAt(Anchor.EYES, avgPos);
         this.withMoveDistance((float)avgPos.distanceToSqr(attackerEntity.position()) + 0.1F);
         return targets;
      } else {
         return targets;
      }
   }

   @Override
   protected Vec3 getOffsetForwardPos(A attacker, Vec3 offsetHeightPos, Vec3 upVec, Vec3 rotVec) {
      return offsetHeightPos.add(rotVec);
   }

   @NonNull
   protected ChargeBarrageAttack<A> getThis() {
      return this;
   }

   @NonNull
   public ChargeBarrageAttack<A> copy() {
      return this.copyExtras(
         new ChargeBarrageAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getInterval(),
            this.quadraticMovement
         )
      );
   }

   public boolean isQuadraticMovement() {
      return this.quadraticMovement;
   }

   public static class Type extends AbstractBarrageAttack.Type<ChargeBarrageAttack<?>> {
      public static final ChargeBarrageAttack.Type INSTANCE = new ChargeBarrageAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ChargeBarrageAttack<?>>, ChargeBarrageAttack<?>> buildCodec(Instance<ChargeBarrageAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset(),
               this.interval(),
               Codec.BOOL.fieldOf("quadratic_movement").forGetter(ChargeBarrageAttack::isQuadraticMovement)
            )
            .apply(instance, this.applyAttackExtras(ChargeBarrageAttack::new));
      }
   }
}
