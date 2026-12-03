package net.arna.jcraft.common.attack.moves.ranger;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.network.c2s.PlayerInputPacket;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.common.util.InputStateManager;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RangerSlideMove extends AbstractSimpleAttack<RangerSlideMove, RangerSpec> {
   private static final double SLIDE_SPEED = 0.75;
   private static final double END_HITBOX_SIZE = 0.75;
   private Vec3 lockedDirection;

   public RangerSlideMove(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.mobilityType = MobilityType.DASH;
      this.withHoldable();
   }

   public void onInitiate(RangerSpec attacker) {
      super.onInitiate(attacker);
      this.lockedDirection = null;
      if (attacker.getUser() instanceof ServerPlayer player) {
         InputStateManager input = PlayerInputPacket.getInputStateManager(player);
         if (input.calcSide() != 0 || input.calcForward() == -1) {
            this.lockedDirection = Vec3.directionFromRotation(0.0F, player.getYRot()).scale(0.75);
         }
      }
   }

   public void activeTick(RangerSpec attacker, int moveStun) {
      if (attacker.isHolding() && moveStun > 0) {
         LivingEntity user = attacker.getUser();
         if (user != null) {
            if (user.onGround()) {
               Vec3 delta = user.getDeltaMovement();
               Vec3 next = delta.add(this.slideDirection(user)).scale(0.5);
               user.setDeltaMovement(next.x, delta.y, next.z);
               user.hurtMarked = true;
            }

            super.activeTick(attacker, moveStun);
         }
      } else {
         attacker.cancelMove();
      }
   }

   private Vec3 slideDirection(LivingEntity user) {
      return this.lockedDirection != null ? this.lockedDirection : Vec3.directionFromRotation(0.0F, user.getYRot()).scale(0.75);
   }

   public boolean shouldPerform(RangerSpec attacker, int moveStun) {
      return attacker.hasUser() && moveStun % 2 == 0;
   }

   protected Set<AABB> calculateBoxes(RangerSpec attacker, LivingEntity user, Vec3 rotVec, Vec3 upVec, Vec3 hPos, Vec3 fPos) {
      double progress = 1.0 - (double)attacker.getMoveStun() / (double)this.getDuration();
      double size = Mth.lerp(progress, (double)this.getHitboxSize(), 0.75);
      return Set.of(createBox(user.getBoundingBox().getCenter(), size).expandTowards(this.slideDirection(user)));
   }

   protected void performHook(RangerSpec attacker, Set<LivingEntity> targets, Set<AABB> boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector) {
      LivingEntity user = attacker.getUserOrThrow();
      Vec3 forward = Vec3.directionFromRotation(0.0F, user.getYRot());

      for (LivingEntity target : targets) {
         Vec3 forceInFront = user.position().add(forward).subtract(target.position()).normalize().scale(0.65);
         JUtils.setVelocity(target, user.getDeltaMovement().scale(0.8).add(forceInFront));
      }
   }

   public void onUserMoveInput(RangerSpec attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
      if (type.getMoveClass() == this.getMoveClass() && !pressed) {
         attacker.cancelMove();
      }
   }

   @NonNull
   @Override
   public MoveType<RangerSlideMove> getMoveType() {
      return RangerSlideMove.Type.INSTANCE;
   }

   @NonNull
   protected RangerSlideMove getThis() {
      return this;
   }

   @NonNull
   public RangerSlideMove copy() {
      return this.copyExtras(
         new RangerSlideMove(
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

   public static class Type extends AbstractSimpleAttack.Type<RangerSlideMove> {
      public static final RangerSlideMove.Type INSTANCE = new RangerSlideMove.Type();

      @NonNull
      @Override
      protected App<Mu<RangerSlideMove>, RangerSlideMove> buildCodec(Instance<RangerSlideMove> instance) {
         return this.attackDefault(instance, RangerSlideMove::new);
      }
   }
}
